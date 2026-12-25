package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.config.CjProperties;
import com.cj.cms.dto.MediaAssetResponse;
import com.cj.cms.entity.MediaAsset;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.Workspace;
import com.cj.cms.mapper.MediaAssetMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.cj.cms.security.AuthPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.UUID;

/**
 * 工作空间私有媒体素材上传与受控读取服务（Q42、Q44、Q48、Q54）。
 * 默认仅所属工作空间已登录用户可读取，未授权用户无法访问草稿图片。
 */
@Service
public class WorkspaceMediaService {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceMediaService.class);
    private static final DateTimeFormatter MONTH_DIR_FORMATTER = DateTimeFormatter.ofPattern("yyyyMM");

    private final WorkspaceMapper workspaceMapper;
    private final SiteMapper siteMapper;
    private final MediaAssetMapper mediaAssetMapper;
    private final CjProperties cjProperties;
    private final TransactionTemplate transactionTemplate;

    public WorkspaceMediaService(
            WorkspaceMapper workspaceMapper,
            SiteMapper siteMapper,
            MediaAssetMapper mediaAssetMapper,
            CjProperties cjProperties,
            TransactionTemplate transactionTemplate
    ) {
        this.workspaceMapper = workspaceMapper;
        this.siteMapper = siteMapper;
        this.mediaAssetMapper = mediaAssetMapper;
        this.cjProperties = cjProperties;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * 上传单张产品图片至工作空间私有存储并计入原始文件存储用量（Q48、Q54）。
     */
    public MediaAssetResponse uploadImage(Long siteId, MultipartFile file, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("请选择要上传的图片文件");
        }

        Site site = findOwnedSite(siteId, workspaceId);
        byte[] bytes = readFileBytes(file, workspaceId, site.getId(), principal.userId());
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
        String storageKey = workspaceId + "/" + now.format(MONTH_DIR_FORMATTER) + "/"
                + UUID.randomUUID().toString().replace("-", "") + "." + detected.extension();
        Path targetPath = resolveSafePath(storageKey);

        boolean fileWritten = false;
        try {
            MediaAsset saved = transactionTemplate.execute(status -> {
                Workspace workspace = workspaceMapper.selectByIdForUpdate(workspaceId);
                if (workspace == null) {
                    throw BusinessException.notFound("工作空间不存在");
                }
                long used = workspace.getUsedStorageBytes() == null ? 0L : workspace.getUsedStorageBytes();
                long maxStorage = workspace.getMaxStorageBytes() == null ? 0L : workspace.getMaxStorageBytes();
                if (maxStorage > 0 && used + bytes.length > maxStorage) {
                    throw BusinessException.conflict("工作空间共享存储空间不足，请联系管理员扩容或清理素材");
                }

                writeToDisk(targetPath, bytes);
                workspace.setUsedStorageBytes(used + bytes.length);
                workspace.setUpdateUserId(principal.userId());
                workspace.setUpdateTime(now);
                workspaceMapper.updateById(workspace);

                MediaAsset asset = new MediaAsset();
                asset.setWorkspaceId(workspaceId);
                asset.setSiteId(site.getId());
                asset.setOriginalName(originalName);
                asset.setContentType(detected.contentType());
                asset.setFileSizeBytes((long) bytes.length);
                asset.setStorageKey(storageKey);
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
            log.info("媒体图片上传成功: workspaceId={}, siteId={}, userId={}, assetId={}, fileName={}, sizeBytes={}",
                    workspaceId, site.getId(), principal.userId(), saved.getId(), originalName, bytes.length);
            return toResponse(saved);
        } catch (RuntimeException ex) {
            if (!fileWritten) {
                deleteQuietly(targetPath);
            }
            log.warn("媒体图片上传失败: workspaceId={}, siteId={}, userId={}, fileName={}, reason={}",
                    workspaceId, site.getId(), principal.userId(), originalName, ex.getMessage());
            throw ex;
        }
    }

    /**
     * 按媒体主键读取当前工作空间拥有的私有图片内容，跨工作空间返回 404（Q48）。
     */
    public LoadedMedia loadOwnedMedia(Long assetId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        MediaAsset asset = mediaAssetMapper.selectOne(
                new LambdaQueryWrapper<MediaAsset>()
                        .eq(MediaAsset::getId, assetId)
                        .eq(MediaAsset::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (asset == null) {
            throw BusinessException.notFound("图片素材不存在或无权访问");
        }
        Path path = resolveSafePath(asset.getStorageKey());
        if (!Files.exists(path)) {
            log.error("媒体底层文件缺失: workspaceId={}, assetId={}, storageKey={}",
                    workspaceId, asset.getId(), asset.getStorageKey());
            throw BusinessException.notFound("图片文件不存在");
        }
        try {
            byte[] content = Files.readAllBytes(path);
            return new LoadedMedia(asset, content);
        } catch (IOException ex) {
            log.error("读取媒体文件失败: workspaceId={}, assetId={}, storageKey={}",
                    workspaceId, asset.getId(), asset.getStorageKey(), ex);
            throw new IllegalStateException("读取图片失败", ex);
        }
    }

    public static String buildPrivateContentPath(Long assetId) {
        return "/api/workspace/media/" + assetId + "/content";
    }

    private MediaAssetResponse toResponse(MediaAsset asset) {
        MediaAssetResponse resp = new MediaAssetResponse();
        resp.setId(String.valueOf(asset.getId()));
        resp.setSiteId(asset.getSiteId() == null ? null : String.valueOf(asset.getSiteId()));
        resp.setOriginalName(asset.getOriginalName());
        resp.setContentType(asset.getContentType());
        resp.setFileSizeBytes(asset.getFileSizeBytes() == null ? 0L : asset.getFileSizeBytes());
        resp.setContentPath(buildPrivateContentPath(asset.getId()));
        resp.setCreateTime(asset.getCreateTime());
        return resp;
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

    /**
     * 通过文件头魔数识别真实图片类型，防止伪造扩展名或上传可执行脚本（Q44）。
     */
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

    /**
     * 已校验归属并读取到内存的私有媒体内容载体。
     */
    public record LoadedMedia(MediaAsset asset, byte[] bytes) {
    }
}
