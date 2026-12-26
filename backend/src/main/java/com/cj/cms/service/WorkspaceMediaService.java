package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.config.CjProperties;
import com.cj.cms.dto.BatchMediaUploadResponse;
import com.cj.cms.dto.CropMediaRequest;
import com.cj.cms.dto.MediaAssetResponse;
import com.cj.cms.dto.MediaReferenceItemResponse;
import com.cj.cms.dto.WorkspaceMediaLibraryResponse;
import com.cj.cms.entity.MediaAsset;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteArticle;
import com.cj.cms.entity.SiteProduct;
import com.cj.cms.entity.Workspace;
import com.cj.cms.mapper.MediaAssetMapper;
import com.cj.cms.mapper.SiteArticleMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SiteProductMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.storage.MediaStorageGateway;
import com.cj.cms.storage.StorageCallContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 工作空间共享媒体素材库、批量上传、派生压缩/裁剪图、引用保护与配额不足提醒服务（Issues #4、#19、#20、#21、#22 · Q42、Q44、Q48、Q53、Q54、Q55、Q57）。
 * 1. 工作空间内所有站点共享原图，跨站复用仅按原图计一次存储额度；
 * 2. 派生压缩图与裁剪展示图始终保留原图且不另计存储额度；
 * 3. 删除素材前扫描产品与文章草稿及已发布引用，存在引用时禁止删除（409），跨企业禁止查看引用（404）；
 * 4. 存储额度不足时拒绝新增并发送站内+邮件提醒，不影响已有公开图片访问。
 */
@Service
public class WorkspaceMediaService {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceMediaService.class);
    private static final DateTimeFormatter MONTH_DIR_FORMATTER = DateTimeFormatter.ofPattern("yyyyMM");
    private static final int MAX_DERIVED_WIDTH = 1280;
    private static final float DERIVED_JPEG_QUALITY = 0.78f;

    private final WorkspaceMapper workspaceMapper;
    private final SiteMapper siteMapper;
    private final MediaAssetMapper mediaAssetMapper;
    private final SiteProductMapper siteProductMapper;
    private final SiteArticleMapper siteArticleMapper;
    private final WorkspaceNotificationService notificationService;
    private final SystemAuditLogService auditLogService;
    private final CjProperties cjProperties;
    private final MediaStorageGateway mediaStorageGateway;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public WorkspaceMediaService(
            WorkspaceMapper workspaceMapper,
            SiteMapper siteMapper,
            MediaAssetMapper mediaAssetMapper,
            SiteProductMapper siteProductMapper,
            SiteArticleMapper siteArticleMapper,
            WorkspaceNotificationService notificationService,
            SystemAuditLogService auditLogService,
            CjProperties cjProperties,
            MediaStorageGateway mediaStorageGateway,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.workspaceMapper = workspaceMapper;
        this.siteMapper = siteMapper;
        this.mediaAssetMapper = mediaAssetMapper;
        this.siteProductMapper = siteProductMapper;
        this.siteArticleMapper = siteArticleMapper;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.cjProperties = cjProperties;
        this.mediaStorageGateway = mediaStorageGateway;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 兼容旧签名的单图上传方法。
     */
    public MediaAssetResponse uploadImage(Long siteId, MultipartFile file, AuthPrincipal principal) {
        return uploadImage(siteId, file, null, null, principal);
    }

    /**
     * 将服务端生成的 AI 背景图字节流按需保存至工作空间共享素材库（复用存储额度校验与幂等保护，Issue #57）。
     */
    public MediaAssetResponse uploadGeneratedImageBytes(
            Long siteId,
            byte[] bytes,
            String originalFilename,
            String folderName,
            String uploadRequestKey,
            AuthPrincipal principal
    ) {
        if (bytes == null || bytes.length == 0) {
            throw BusinessException.badRequest("生成的图片数据为空");
        }
        String fileName = (originalFilename == null || originalFilename.isBlank()) ? "ai-background.png" : originalFilename;
        MultipartFile inMemory = new MultipartFile() {
            @Override public String getName() { return "file"; }
            @Override public String getOriginalFilename() { return fileName; }
            @Override public String getContentType() { return "image/png"; }
            @Override public boolean isEmpty() { return bytes.length == 0; }
            @Override public long getSize() { return bytes.length; }
            @Override public byte[] getBytes() { return bytes; }
            @Override public java.io.InputStream getInputStream() { return new ByteArrayInputStream(bytes); }
            @Override public void transferTo(java.io.File dest) throws IOException { Files.write(dest.toPath(), bytes); }
        };
        return uploadImage(siteId, inMemory, folderName, uploadRequestKey, principal);
    }

    /**
     * 上传单张图片至工作空间共享素材库：
     * - 支持 {@code uploadRequestKey} 幂等重试，不产生重复素材也不重复计额；
     * - 仅将原图大小计入 {@code workspace.used_storage_bytes}，派生压缩图不计入额度（Q54）；
     * - 额度不足时触发双渠道站内+邮件提醒（Issue #21 · Q55、Q57），且绝不影响已有图片访问。
     */
    public MediaAssetResponse uploadImage(
            Long siteId,
            MultipartFile file,
            String rawFolderName,
            String rawUploadRequestKey,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("请选择要上传的图片文件");
        }

        Site site = siteId == null ? null : findOwnedSite(siteId, workspaceId);
        String folderName = sanitizeFolderName(rawFolderName);
        String uploadRequestKey = normalizeKey(rawUploadRequestKey);

        // 幂等重查：重试相同 uploadRequestKey 直接返回原素材（Issue #20）
        if (uploadRequestKey != null) {
            MediaAsset existing = findByUploadKey(workspaceId, uploadRequestKey);
            if (existing != null) {
                MediaAssetResponse resp = toResponse(existing, site == null ? "" : site.getName(), 0);
                resp.setNewlyCreated(false);
                return resp;
            }
        }

        byte[] bytes = readFileBytes(file, workspaceId, site == null ? null : site.getId(), principal.userId());
        long maxBytes = cjProperties.getStorage().getMaxImageSizeBytes();
        if (bytes.length > maxBytes) {
            throw BusinessException.badRequest("单张图片大小不能超过 " + (maxBytes / (1024 * 1024)) + " MB");
        }

        DetectedImage detected = detectImageType(bytes);
        if (detected == null) {
            throw BusinessException.badRequest("仅支持 PNG、JPG、WebP 或 GIF 格式的有效图片");
        }

        String originalName = sanitizeOriginalName(file.getOriginalFilename(), detected.extension());
        String sha256 = sha256Hex(bytes);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String monthDir = now.format(MONTH_DIR_FORMATTER);
        String fileToken = UUID.randomUUID().toString().replace("-", "");
        String storageKey = workspaceId + "/" + monthDir + "/" + fileToken + "." + detected.extension();

        // 生成派生压缩版本（仅写私有存储派生目录，不计入工作空间存储额度，Q54、#78）
        DerivedVariant derived = buildDerivedCompressedVariant(bytes, detected);
        String compressedStorageKey = null;
        if (derived != null) {
            compressedStorageKey = "derived/" + workspaceId + "/" + monthDir + "/" + fileToken + "." + derived.extension();
        }

        final String finalCompressedKey = compressedStorageKey;
        final StorageCallContext storageCtx = StorageCallContext.of(workspaceId, site == null ? null : site.getId(), null, "UPLOAD_PRIVATE");
        boolean fileWritten = false;
        QuotaExceededInfo[] quotaExceededHolder = { null };

        try {
            MediaAsset saved = transactionTemplate.execute(status -> {
                if (uploadRequestKey != null) {
                    MediaAsset recheck = findByUploadKey(workspaceId, uploadRequestKey);
                    if (recheck != null) {
                        return recheck;
                    }
                }

                Workspace workspace = workspaceMapper.selectByIdForUpdate(workspaceId);
                if (workspace == null) {
                    throw BusinessException.notFound("工作空间不存在");
                }
                long used = workspace.getUsedStorageBytes() == null ? 0L : workspace.getUsedStorageBytes();
                long maxStorage = workspace.getMaxStorageBytes() == null ? 0L : workspace.getMaxStorageBytes();
                if (maxStorage > 0 && used + bytes.length > maxStorage) {
                    quotaExceededHolder[0] = new QuotaExceededInfo(
                            workspaceId,
                            site == null ? null : site.getId(),
                            used,
                            maxStorage,
                            bytes.length,
                            originalName
                    );
                    throw BusinessException.conflict(
                            "工作空间共享存储空间不足（已用 " + formatBytes(used)
                                    + " / 上限 " + formatBytes(maxStorage)
                                    + "，本次文件 " + formatBytes(bytes.length) + "），请联系平台管理员扩容或清理未引用素材"
                    );
                }

                mediaStorageGateway.writePrivate(storageKey, bytes, detected.contentType(), storageCtx);
                if (derived != null && finalCompressedKey != null) {
                    mediaStorageGateway.writePrivate(finalCompressedKey, derived.bytes(), derived.contentType(), storageCtx);
                }

                // 严格只按原图字节数计费，派生压缩图绝不重复计额（Q54）
                workspace.setUsedStorageBytes(used + bytes.length);
                workspace.setUpdateUserId(principal.userId());
                workspace.setUpdateTime(now);
                workspaceMapper.updateById(workspace);

                MediaAsset asset = new MediaAsset();
                asset.setWorkspaceId(workspaceId);
                asset.setSiteId(site == null ? null : site.getId());
                asset.setFolderName(folderName);
                asset.setUploadRequestKey(uploadRequestKey);
                asset.setOriginalName(originalName);
                asset.setContentType(detected.contentType());
                asset.setFileSizeBytes((long) bytes.length);
                asset.setStorageKey(storageKey);
                asset.setCompressedStorageKey(finalCompressedKey);
                asset.setCompressedContentType(derived == null ? null : derived.contentType());
                asset.setCompressedSizeBytes(derived == null ? 0L : (long) derived.bytes().length);
                asset.setWidth(derived == null ? null : derived.originalWidth());
                asset.setHeight(derived == null ? null : derived.originalHeight());
                asset.setSha256(sha256);
                asset.setIsPublic(0);
                asset.setCreateUserId(principal.userId());
                asset.setUpdateUserId(principal.userId());
                asset.setCreateTime(now);
                asset.setUpdateTime(now);
                asset.setIsDeleted(0);
                mediaAssetMapper.insert(asset);
                return asset;
            });
            fileWritten = true;
            boolean newlyCreated = uploadRequestKey == null || saved.getStorageKey().equals(storageKey);
            log.info("媒体图片上传成功: workspaceId={}, siteId={}, assetId={}, fileName={}, origBytes={}, derivedBytes={}, newlyCreated={}",
                    workspaceId, site == null ? null : site.getId(), saved.getId(), originalName,
                    bytes.length, derived == null ? 0 : derived.bytes().length, newlyCreated);
            MediaAssetResponse resp = toResponse(saved, site == null ? "" : site.getName(), 0);
            resp.setNewlyCreated(newlyCreated);
            return resp;
        } catch (DuplicateKeyException dupEx) {
            mediaStorageGateway.deletePrivateQuietly(storageKey, storageCtx);
            if (finalCompressedKey != null) mediaStorageGateway.deletePrivateQuietly(finalCompressedKey, storageCtx);
            if (uploadRequestKey != null) {
                MediaAsset existing = findByUploadKey(workspaceId, uploadRequestKey);
                if (existing != null) {
                    MediaAssetResponse resp = toResponse(existing, site == null ? "" : site.getName(), 0);
                    resp.setNewlyCreated(false);
                    return resp;
                }
            }
            throw dupEx;
        } catch (RuntimeException ex) {
            if (!fileWritten) {
                mediaStorageGateway.deletePrivateQuietly(storageKey, storageCtx);
                if (finalCompressedKey != null) mediaStorageGateway.deletePrivateQuietly(finalCompressedKey, storageCtx);
            }
            if (quotaExceededHolder[0] != null) {
                dispatchStorageQuotaNotification(quotaExceededHolder[0]);
            }
            log.warn("媒体图片上传失败: workspaceId={}, siteId={}, userId={}, fileName={}, reason={}",
                    workspaceId, site == null ? null : site.getId(), principal.userId(), originalName, ex.getMessage());
            throw ex;
        }
    }

    /**
     * 批量上传图片（Issue #20）：逐文件独立处理并返回逐项成功/失败明细，单张失败绝不影响同批次其他有效文件。
     */
    public BatchMediaUploadResponse batchUploadImages(
            Long siteId,
            List<MultipartFile> files,
            String folderName,
            List<String> uploadKeys,
            AuthPrincipal principal
    ) {
        if (files == null || files.isEmpty()) {
            throw BusinessException.badRequest("请选择至少一个要上传的图片文件");
        }
        List<BatchMediaUploadResponse.ItemResult> results = new ArrayList<>(files.size());
        int successCount = 0;
        int failedCount = 0;

        for (int i = 0; i < files.size(); i++) {
            MultipartFile file = files.get(i);
            String key = (uploadKeys != null && i < uploadKeys.size()) ? uploadKeys.get(i) : null;
            BatchMediaUploadResponse.ItemResult item = new BatchMediaUploadResponse.ItemResult();
            item.setIndex(i);
            item.setOriginalName(file == null ? "" : (file.getOriginalFilename() == null ? "" : file.getOriginalFilename()));
            try {
                MediaAssetResponse uploaded = uploadImage(siteId, file, folderName, key, principal);
                item.setSuccess(true);
                item.setAsset(uploaded);
                successCount++;
            } catch (Exception ex) {
                item.setSuccess(false);
                item.setErrorMessage(ex.getMessage() == null ? "上传失败" : ex.getMessage());
                failedCount++;
            }
            results.add(item);
        }

        BatchMediaUploadResponse resp = new BatchMediaUploadResponse();
        resp.setTotal(files.size());
        resp.setSuccessCount(successCount);
        resp.setFailedCount(failedCount);
        resp.setItems(results);
        return resp;
    }

    /**
     * 查询当前工作空间共享素材库，支持按站点、文件夹与关键词筛选，展示存储配额与每个素材的引用次数（Issue #19）。
     */
    public WorkspaceMediaLibraryResponse listWorkspaceMedia(
            Long filterSiteId,
            String folder,
            String keyword,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        Workspace workspace = workspaceMapper.selectById(workspaceId);
        if (workspace == null) {
            throw BusinessException.notFound("工作空间不存在");
        }
        if (filterSiteId != null) {
            findOwnedSite(filterSiteId, workspaceId);
        }

        List<MediaAsset> allWorkspaceAssets = mediaAssetMapper.selectList(
                new LambdaQueryWrapper<MediaAsset>()
                        .eq(MediaAsset::getWorkspaceId, workspaceId)
                        .orderByDesc(MediaAsset::getCreateTime)
                        .orderByDesc(MediaAsset::getId)
        );

        Map<Long, String> siteNameMap = siteMapper.selectList(
                        new LambdaQueryWrapper<Site>().eq(Site::getWorkspaceId, workspaceId)
                ).stream()
                .collect(Collectors.toMap(Site::getId, Site::getName, (a, b) -> a));

        Set<String> folders = new LinkedHashSet<>();
        for (MediaAsset a : allWorkspaceAssets) {
            if (a.getFolderName() != null && !a.getFolderName().isBlank()) {
                folders.add(a.getFolderName().trim());
            }
        }

        String folderFilter = folder == null ? "" : folder.trim().toLowerCase(Locale.ROOT);
        String kwFilter = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);

        List<MediaAsset> filtered = allWorkspaceAssets.stream().filter(a -> {
            if (filterSiteId != null && !filterSiteId.equals(a.getSiteId())) {
                return false;
            }
            if (!folderFilter.isEmpty()) {
                String af = a.getFolderName() == null ? "" : a.getFolderName().trim().toLowerCase(Locale.ROOT);
                if (!af.equals(folderFilter)) {
                    return false;
                }
            }
            if (!kwFilter.isEmpty()) {
                String hay = ((a.getOriginalName() == null ? "" : a.getOriginalName()) + " "
                        + (a.getFolderName() == null ? "" : a.getFolderName())).toLowerCase(Locale.ROOT);
                if (!hay.contains(kwFilter)) {
                    return false;
                }
            }
            return true;
        }).toList();

        // 批量构建引用计数，避免 N+1 查询
        Map<Long, Integer> refCountMap = buildReferenceCounts(workspaceId);

        List<MediaAssetResponse> items = filtered.stream().map(a -> {
            String siteName = a.getSiteId() == null ? "" : siteNameMap.getOrDefault(a.getSiteId(), "");
            return toResponse(a, siteName, refCountMap.getOrDefault(a.getId(), 0));
        }).toList();

        WorkspaceMediaLibraryResponse resp = new WorkspaceMediaLibraryResponse();
        resp.setUsedStorageBytes(workspace.getUsedStorageBytes() == null ? 0L : workspace.getUsedStorageBytes());
        resp.setMaxStorageBytes(workspace.getMaxStorageBytes() == null ? 0L : workspace.getMaxStorageBytes());
        resp.setFolders(new ArrayList<>(folders));
        resp.setItems(items);
        return resp;
    }

    /**
     * 查看指定媒体素材在当前工作空间内的全部引用明细（产品草稿/已发布、文章草稿/已发布），跨企业返回 404（Issues #19、#22）。
     */
    public List<MediaReferenceItemResponse> listMediaReferences(Long assetId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        MediaAsset asset = findOwnedAsset(assetId, workspaceId);
        return scanReferencesForAsset(workspaceId, asset.getId());
    }

    /**
     * 删除未被引用的工作空间媒体素材：存在任意产品/文章引用时拒绝删除（409），避免线上断图（Issues #19、#22）。
     */
    public void deleteMedia(Long assetId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        transactionTemplate.executeWithoutResult(status -> {
            MediaAsset asset = findOwnedAsset(assetId, workspaceId);
            List<MediaReferenceItemResponse> refs = scanReferencesForAsset(workspaceId, asset.getId());
            if (!refs.isEmpty()) {
                throw BusinessException.conflict(
                        "该素材正被 " + refs.size() + " 处内容引用（如：" + refs.get(0).getTargetTitle()
                                + "），请先移除引用后再删除"
                );
            }
            Workspace workspace = workspaceMapper.selectByIdForUpdate(workspaceId);
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            long fileSize = asset.getFileSizeBytes() == null ? 0L : asset.getFileSizeBytes();
            if (workspace != null) {
                long currentUsed = workspace.getUsedStorageBytes() == null ? 0L : workspace.getUsedStorageBytes();
                workspace.setUsedStorageBytes(Math.max(0L, currentUsed - fileSize));
                workspace.setUpdateUserId(principal.userId());
                workspace.setUpdateTime(now);
                workspaceMapper.updateById(workspace);
            }
            asset.setUpdateUserId(principal.userId());
            asset.setUpdateTime(now);
            mediaAssetMapper.updateById(asset);
            mediaAssetMapper.deleteById(asset.getId());

            auditLogService.recordIfImpersonating(
                    principal,
                    "MEDIA_DELETE",
                    asset.getSiteId(),
                    "MEDIA_ASSET",
                    String.valueOf(asset.getId()),
                    Map.of("originalName", asset.getOriginalName(), "freedBytes", fileSize)
            );
            log.info("逻辑删除未引用媒体素材: workspaceId={}, assetId={}, freedBytes={}",
                    workspaceId, asset.getId(), fileSize);
        });
    }

    /**
     * 基于保留的原图裁剪生成新的派生展示图：始终保留原图文件，且绝不额外扣减存储额度（Issue #20 · Q54、#78）。
     * 裁剪后同步吊销该素材在公开展示桶中的旧版本，确保旧版本展示图 URL 立即失效。
     */
    public MediaAssetResponse cropMedia(Long assetId, CropMediaRequest req, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        MediaAsset asset = findOwnedAsset(assetId, workspaceId);
        StorageCallContext readCtx = StorageCallContext.of(workspaceId, asset.getSiteId(), assetId, "CROP_READ_ORIGINAL");
        byte[] origBytes = mediaStorageGateway.readPrivate(asset.getStorageKey(), readCtx)
                .orElseThrow(() -> BusinessException.notFound("原图文件不存在"));

        byte[] croppedBytes;
        String cropJson;
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(origBytes));
            if (src == null) {
                throw BusinessException.badRequest("当前图片格式暂不支持在线裁剪");
            }
            int x = Math.min(Math.max(0, req.getX()), Math.max(0, src.getWidth() - 1));
            int y = Math.min(Math.max(0, req.getY()), Math.max(0, src.getHeight() - 1));
            int w = Math.min(req.getWidth(), src.getWidth() - x);
            int h = Math.min(req.getHeight(), src.getHeight() - y);
            if (w <= 0 || h <= 0) {
                throw BusinessException.badRequest("裁剪区域超出原图尺寸");
            }
            BufferedImage sub = src.getSubimage(x, y, w, h);
            croppedBytes = encodeJpegVariant(sub, MAX_DERIVED_WIDTH);
            cropJson = objectMapper.writeValueAsString(Map.of("x", x, "y", y, "width", w, "height", h));
        } catch (BusinessException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IllegalStateException("裁剪图片失败", ex);
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String derivedKey = "derived/" + workspaceId + "/" + now.format(MONTH_DIR_FORMATTER)
                + "/crop_" + UUID.randomUUID().toString().replace("-", "") + ".jpg";
        StorageCallContext writeCtx = StorageCallContext.of(workspaceId, asset.getSiteId(), assetId, "CROP_WRITE_DERIVED");
        mediaStorageGateway.writePrivate(derivedKey, croppedBytes, "image/jpeg", writeCtx);

        MediaAssetResponse response = transactionTemplate.execute(status -> {
            MediaAsset latest = findOwnedAsset(assetId, workspaceId);
            latest.setCompressedStorageKey(derivedKey);
            latest.setCompressedContentType("image/jpeg");
            latest.setCompressedSizeBytes((long) croppedBytes.length);
            latest.setCropJson(cropJson);
            latest.setUpdateUserId(principal.userId());
            latest.setUpdateTime(now);
            mediaAssetMapper.updateById(latest);
            return toResponse(latest, "", scanReferencesForAsset(workspaceId, latest.getId()).size());
        });
        // 清理公开展示桶中旧版本展示图（#78）
        mediaStorageGateway.revokePublishedDisplayForAssetAcrossSites(workspaceId, assetId);
        return response;
    }

    /**
     * 替换素材的前台派生展示图（始终保留原图文件，不重复扣减存储额度，Issue #20、#78）。
     */
    public MediaAssetResponse replaceDisplayVariant(Long assetId, MultipartFile file, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("请上传用于替换的图片文件");
        }
        MediaAsset asset = findOwnedAsset(assetId, workspaceId);
        byte[] bytes = readFileBytes(file, workspaceId, asset.getSiteId(), principal.userId());
        DetectedImage detected = detectImageType(bytes);
        if (detected == null) {
            throw BusinessException.badRequest("仅支持 PNG、JPG、WebP 或 GIF 格式的有效图片");
        }
        DerivedVariant derived = buildDerivedCompressedVariant(bytes, detected);
        byte[] variantBytes = derived != null ? derived.bytes() : bytes;
        String variantType = derived != null ? derived.contentType() : detected.contentType();
        String ext = derived != null ? derived.extension() : detected.extension();

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String derivedKey = "derived/" + workspaceId + "/" + now.format(MONTH_DIR_FORMATTER)
                + "/replace_" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        StorageCallContext writeCtx = StorageCallContext.of(workspaceId, asset.getSiteId(), assetId, "REPLACE_WRITE_DERIVED");
        mediaStorageGateway.writePrivate(derivedKey, variantBytes, variantType, writeCtx);

        MediaAssetResponse response = transactionTemplate.execute(status -> {
            MediaAsset latest = findOwnedAsset(assetId, workspaceId);
            latest.setCompressedStorageKey(derivedKey);
            latest.setCompressedContentType(variantType);
            latest.setCompressedSizeBytes((long) variantBytes.length);
            latest.setUpdateUserId(principal.userId());
            latest.setUpdateTime(now);
            mediaAssetMapper.updateById(latest);
            return toResponse(latest, "", scanReferencesForAsset(workspaceId, latest.getId()).size());
        });
        mediaStorageGateway.revokePublishedDisplayForAssetAcrossSites(workspaceId, assetId);
        return response;
    }

    /**
     * 按媒体主键读取当前工作空间拥有的私有图片（默认原图，支持 variant=compressed 读取派生压缩图）。
     */
    public LoadedMedia loadOwnedMedia(Long assetId, AuthPrincipal principal) {
        return loadOwnedMedia(assetId, "original", principal);
    }

    public LoadedMedia loadOwnedMedia(Long assetId, String variant, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        MediaAsset asset = findOwnedAsset(assetId, workspaceId);
        boolean wantCompressed = "compressed".equalsIgnoreCase(variant);
        return readMediaBytes(asset, wantCompressed);
    }

    /**
     * 读取公开访问时的图片字节：优先返回派生压缩图以降低带宽与提升加载速度，缺失时平滑回退原图（Issue #20）。
     */
    public LoadedMedia loadPublicMediaVariant(MediaAsset asset, boolean preferCompressed) {
        return readMediaBytes(asset, preferCompressed);
    }

    public static String buildPrivateContentPath(Long assetId) {
        return "/api/workspace/media/" + assetId + "/content";
    }

    public static String buildPrivateCompressedPath(Long assetId) {
        return "/api/workspace/media/" + assetId + "/content?variant=compressed";
    }

    private LoadedMedia readMediaBytes(MediaAsset asset, boolean preferCompressed) {
        StorageCallContext readCtx = StorageCallContext.of(
                asset.getWorkspaceId(), asset.getSiteId(), asset.getId(),
                preferCompressed ? "READ_PRIVATE_DERIVED" : "READ_PRIVATE_ORIGINAL"
        );
        if (preferCompressed && asset.getCompressedStorageKey() != null && !asset.getCompressedStorageKey().isBlank()) {
            var compressed = mediaStorageGateway.readPrivate(asset.getCompressedStorageKey(), readCtx);
            if (compressed.isPresent()) {
                String ct = asset.getCompressedContentType() == null ? asset.getContentType() : asset.getCompressedContentType();
                return new LoadedMedia(asset, compressed.get(), ct, "compressed");
            }
        }
        var original = mediaStorageGateway.readPrivate(asset.getStorageKey(), readCtx);
        if (original.isEmpty()) {
            log.error("媒体底层文件缺失: workspaceId={}, assetId={}, storageKey={}",
                    asset.getWorkspaceId(), asset.getId(), asset.getStorageKey());
            throw BusinessException.notFound("图片文件不存在");
        }
        return new LoadedMedia(asset, original.get(), asset.getContentType(), "original");
    }

    private void dispatchStorageQuotaNotification(QuotaExceededInfo info) {
        try {
            String key = "QUOTA_STORAGE_EXCEEDED:" + info.workspaceId() + ":" + info.maxBytes()
                    + ":" + LocalDateTime.now(ZoneOffset.UTC).toLocalDate();
            String title = "存储空间不足：当前已用 " + formatBytes(info.usedBytes()) + " / " + formatBytes(info.maxBytes());
            String content = "上传文件「" + info.fileName() + "」（" + formatBytes(info.fileBytes())
                    + "）超出工作空间共享存储上限。已发布图片仍可正常访问，请清理未引用素材或联系平台管理员扩容。";
            notificationService.dispatchBusinessNotification(
                    info.workspaceId(),
                    info.siteId(),
                    "QUOTA_STORAGE_EXCEEDED",
                    key,
                    "WORKSPACE",
                    info.workspaceId(),
                    title,
                    content,
                    "[CJ CMS] 工作空间存储空间不足提醒",
                    content
            );
        } catch (Exception ex) {
            log.warn("发送存储空间不足提醒异常（已吞并）: workspaceId={}", info.workspaceId(), ex);
        }
    }

    private Map<Long, Integer> buildReferenceCounts(Long workspaceId) {
        Map<Long, Integer> counts = new java.util.HashMap<>();
        List<SiteProduct> products = siteProductMapper.selectList(
                new LambdaQueryWrapper<SiteProduct>().eq(SiteProduct::getWorkspaceId, workspaceId)
        );
        List<SiteArticle> articles = siteArticleMapper.selectList(
                new LambdaQueryWrapper<SiteArticle>().eq(SiteArticle::getWorkspaceId, workspaceId)
        );
        List<MediaAsset> assets = mediaAssetMapper.selectList(
                new LambdaQueryWrapper<MediaAsset>()
                        .select(MediaAsset::getId)
                        .eq(MediaAsset::getWorkspaceId, workspaceId)
        );
        for (MediaAsset asset : assets) {
            String idStr = String.valueOf(asset.getId());
            String quoted = "\"" + idStr + "\"";
            int c = 0;
            for (SiteProduct p : products) {
                if (containsId(p.getImagesJson(), quoted)) c++;
                if (containsId(p.getPublishedSnapshotJson(), quoted)) c++;
            }
            for (SiteArticle a : articles) {
                if (asset.getId().equals(a.getCoverImageAssetId()) || containsId(a.getBodyMediaAssetIdsJson(), idStr)) {
                    c++;
                }
                if (containsId(a.getPublishedSnapshotJson(), idStr)) {
                    c++;
                }
            }
            counts.put(asset.getId(), c);
        }
        return counts;
    }

    private List<MediaReferenceItemResponse> scanReferencesForAsset(Long workspaceId, Long assetId) {
        String idStr = String.valueOf(assetId);
        String quoted = "\"" + idStr + "\"";
        Map<Long, String> siteNameMap = siteMapper.selectList(
                        new LambdaQueryWrapper<Site>().eq(Site::getWorkspaceId, workspaceId)
                ).stream()
                .collect(Collectors.toMap(Site::getId, Site::getName, (a, b) -> a));

        List<MediaReferenceItemResponse> refs = new ArrayList<>();
        List<SiteProduct> products = siteProductMapper.selectList(
                new LambdaQueryWrapper<SiteProduct>().eq(SiteProduct::getWorkspaceId, workspaceId)
        );
        for (SiteProduct p : products) {
            String sName = siteNameMap.getOrDefault(p.getSiteId(), "");
            if (containsId(p.getImagesJson(), quoted)) {
                refs.add(new MediaReferenceItemResponse(
                        "PRODUCT_DRAFT", String.valueOf(p.getSiteId()), sName, String.valueOf(p.getId()), p.getName()
                ));
            }
            if (containsId(p.getPublishedSnapshotJson(), quoted)) {
                refs.add(new MediaReferenceItemResponse(
                        "PRODUCT_PUBLISHED", String.valueOf(p.getSiteId()), sName, String.valueOf(p.getId()), p.getName()
                ));
            }
        }

        List<SiteArticle> articles = siteArticleMapper.selectList(
                new LambdaQueryWrapper<SiteArticle>().eq(SiteArticle::getWorkspaceId, workspaceId)
        );
        for (SiteArticle a : articles) {
            String sName = siteNameMap.getOrDefault(a.getSiteId(), "");
            if (assetId.equals(a.getCoverImageAssetId()) || containsId(a.getBodyMediaAssetIdsJson(), idStr)) {
                refs.add(new MediaReferenceItemResponse(
                        "ARTICLE_DRAFT", String.valueOf(a.getSiteId()), sName, String.valueOf(a.getId()), a.getTitle()
                ));
            }
            if (containsId(a.getPublishedSnapshotJson(), idStr)) {
                refs.add(new MediaReferenceItemResponse(
                        "ARTICLE_PUBLISHED", String.valueOf(a.getSiteId()), sName, String.valueOf(a.getId()), a.getTitle()
                ));
            }
        }
        return refs;
    }

    private boolean containsId(String text, String token) {
        return text != null && !text.isEmpty() && text.contains(token);
    }

    private DerivedVariant buildDerivedCompressedVariant(byte[] rawBytes, DetectedImage detected) {
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(rawBytes));
            if (src == null) {
                return null;
            }
            byte[] jpegBytes = encodeJpegVariant(src, MAX_DERIVED_WIDTH);
            return new DerivedVariant(jpegBytes, "image/jpeg", "jpg", src.getWidth(), src.getHeight());
        } catch (Exception ex) {
            log.debug("生成派生压缩图跳过（将直接使用原图）: type={}, reason={}", detected.contentType(), ex.getMessage());
            return null;
        }
    }

    private byte[] encodeJpegVariant(BufferedImage src, int maxWidth) throws IOException {
        int targetW = src.getWidth();
        int targetH = src.getHeight();
        if (targetW > maxWidth && maxWidth > 0) {
            double ratio = (double) maxWidth / targetW;
            targetW = maxWidth;
            targetH = Math.max(1, (int) Math.round(targetH * ratio));
        }

        BufferedImage rgb = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, targetW, targetH);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, 0, 0, targetW, targetH, null);
        } finally {
            g.dispose();
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
        if (!writers.hasNext()) {
            ImageIO.write(rgb, "jpg", baos);
            return baos.toByteArray();
        }
        ImageWriter writer = writers.next();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(DERIVED_JPEG_QUALITY);
            }
            writer.write(null, new IIOImage(rgb, null, null), param);
        } finally {
            writer.dispose();
        }
        return baos.toByteArray();
    }

    private MediaAssetResponse toResponse(MediaAsset asset, String siteName, int referenceCount) {
        MediaAssetResponse resp = new MediaAssetResponse();
        resp.setId(String.valueOf(asset.getId()));
        resp.setSiteId(asset.getSiteId() == null ? null : String.valueOf(asset.getSiteId()));
        resp.setSiteName(siteName == null ? "" : siteName);
        resp.setFolderName(asset.getFolderName() == null ? "" : asset.getFolderName());
        resp.setOriginalName(asset.getOriginalName());
        resp.setContentType(asset.getContentType());
        resp.setFileSizeBytes(asset.getFileSizeBytes() == null ? 0L : asset.getFileSizeBytes());
        boolean hasCompressed = asset.getCompressedStorageKey() != null && !asset.getCompressedStorageKey().isBlank();
        resp.setHasCompressedVariant(hasCompressed);
        resp.setCompressedSizeBytes(asset.getCompressedSizeBytes() == null ? 0L : asset.getCompressedSizeBytes());
        resp.setWidth(asset.getWidth());
        resp.setHeight(asset.getHeight());
        resp.setCropJson(asset.getCropJson());
        resp.setReferenceCount(referenceCount);
        resp.setContentPath(buildPrivateContentPath(asset.getId()));
        resp.setCompressedContentPath(buildPrivateCompressedPath(asset.getId()));
        resp.setCreateTime(asset.getCreateTime());
        return resp;
    }

    private MediaAsset findOwnedAsset(Long assetId, Long workspaceId) {
        MediaAsset asset = mediaAssetMapper.selectOne(
                new LambdaQueryWrapper<MediaAsset>()
                        .eq(MediaAsset::getId, assetId)
                        .eq(MediaAsset::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (asset == null) {
            throw BusinessException.notFound("图片素材不存在或无权访问");
        }
        return asset;
    }

    private MediaAsset findByUploadKey(Long workspaceId, String uploadRequestKey) {
        return mediaAssetMapper.selectOne(
                new LambdaQueryWrapper<MediaAsset>()
                        .eq(MediaAsset::getWorkspaceId, workspaceId)
                        .eq(MediaAsset::getUploadRequestKey, uploadRequestKey)
                        .last("LIMIT 1")
        );
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
    }

    private Site findOwnedSite(Long siteId, Long workspaceId) {
        Site site = siteMapper.selectOne(
                new LambdaQueryWrapper<Site>()
                        .eq(Site::getId, siteId)
                        .eq(Site::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (site == null) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }
        return site;
    }

    private byte[] readFileBytes(MultipartFile file, Long workspaceId, Long siteId, Long userId) {
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length == 0) {
                throw BusinessException.badRequest("上传的图片文件为空");
            }
            return bytes;
        } catch (IOException ex) {
            log.warn("读取上传文件流失败: workspaceId={}, siteId={}, userId={}, fileName={}",
                    workspaceId, siteId, userId, file.getOriginalFilename(), ex);
            throw BusinessException.badRequest("读取上传文件失败，请重试");
        }
    }

    private Path resolveSafePath(String storageKey) {
        Path root = Paths.get(cjProperties.getStorage().getLocalDir()).toAbsolutePath().normalize();
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.startsWith(root)) {
            throw BusinessException.badRequest("非法的存储路径");
        }
        return resolved;
    }

    private void writeToDisk(Path targetPath, byte[] bytes) {
        try {
            Path parent = targetPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(targetPath, bytes);
        } catch (IOException ex) {
            throw new IllegalStateException("写入图片文件失败", ex);
        }
    }

    private void deleteQuietly(Path targetPath) {
        try {
            Files.deleteIfExists(targetPath);
        } catch (IOException ignored) {
        }
    }

    private String sanitizeFolderName(String raw) {
        if (raw == null || raw.isBlank()) return "";
        String cleaned = raw.trim().replace('\\', '/').replaceAll("/+", "/").replaceAll("^/|/$", "");
        return cleaned.length() > 128 ? cleaned.substring(0, 128) : cleaned;
    }

    private String normalizeKey(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String t = raw.trim();
        return t.length() > 128 ? t.substring(0, 128) : t;
    }

    private String sanitizeOriginalName(String rawName, String ext) {
        if (rawName == null || rawName.isBlank()) {
            return "image." + ext;
        }
        String base = rawName.replace('\\', '/');
        int slashIdx = base.lastIndexOf('/');
        if (slashIdx >= 0) {
            base = base.substring(slashIdx + 1);
        }
        base = base.trim();
        if (base.isEmpty()) {
            return "image." + ext;
        }
        return base.length() > 200 ? base.substring(0, 200) : base;
    }

    private String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            return "";
        }
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
        return String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024 * 1024));
    }

    private DetectedImage detectImageType(byte[] data) {
        if (data.length >= 8
                && (data[0] & 0xFF) == 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47
                && data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A) {
            return new DetectedImage("image/png", "png");
        }
        if (data.length >= 3
                && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return new DetectedImage("image/jpeg", "jpg");
        }
        if (data.length >= 6
                && data[0] == 'G' && data[1] == 'I' && data[2] == 'F' && data[3] == '8'
                && (data[4] == '7' || data[4] == '9') && data[5] == 'a') {
            return new DetectedImage("image/gif", "gif");
        }
        if (data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return new DetectedImage("image/webp", "webp");
        }
        return null;
    }

    private record DetectedImage(String contentType, String extension) {
    }

    private record DerivedVariant(
            byte[] bytes,
            String contentType,
            String extension,
            int originalWidth,
            int originalHeight
    ) {
    }

    private record QuotaExceededInfo(
            Long workspaceId,
            Long siteId,
            long usedBytes,
            long maxBytes,
            long fileBytes,
            String fileName
    ) {
    }

    /**
     * 已校验归属并读取到内存的媒体内容载体（区分原图与派生压缩图）。
     */
    public record LoadedMedia(MediaAsset asset, byte[] bytes, String contentType, String variant) {
        public LoadedMedia(MediaAsset asset, byte[] bytes) {
            this(asset, bytes, asset.getContentType(), "original");
        }
    }
}
