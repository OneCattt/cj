package com.cj.cms.storage;

import com.cj.cms.config.CjProperties;
import com.cj.cms.service.SystemAuditLogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 私有 Cloudflare R2 / S3 兼容对象存储客户端（零重型 SDK 依赖，原生 Java HttpClient + AWS SigV4，Issue #78）：
 * 1. 严格分离私有桶（原图/草稿）与独立公开展示图桶；
 * 2. 支持单次超时、5xx/网络异常重试、失败快速抛出供业务事务回滚；
 * 3. 全量结构化持久化外部调用日志至 system_audit_log（含 traceId、耗时、HTTP 状态、素材/站点 ID、错误类型），
 *    严格脱敏绝不记录 AccessKey/SecretKey/Authorization/Signature。
 */
@Component
public class R2S3MediaObjectStorage implements MediaObjectStorage {

    private static final Logger log = LoggerFactory.getLogger(R2S3MediaObjectStorage.class);
    private static final DateTimeFormatter AMZ_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP_FMT = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final CjProperties cjProperties;
    private final SystemAuditLogService auditLogService;
    private final HttpClient httpClient;

    public R2S3MediaObjectStorage(CjProperties cjProperties, SystemAuditLogService auditLogService) {
        this.cjProperties = cjProperties;
        this.auditLogService = auditLogService;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public void putPrivateObject(String key, byte[] bytes, String contentType, StorageCallContext ctx) {
        executeWithRetry("PUT", "PRIVATE", cjProperties.getStorage().getR2PrivateBucket(), key, bytes, contentType, ctx);
    }

    @Override
    public Optional<byte[]> getPrivateObject(String key, StorageCallContext ctx) {
        HttpResponse<byte[]> resp = executeWithRetry("GET", "PRIVATE", cjProperties.getStorage().getR2PrivateBucket(), key, new byte[0], null, ctx);
        if (resp.statusCode() == 404) {
            return Optional.empty();
        }
        return Optional.ofNullable(resp.body());
    }

    @Override
    public boolean existsPrivateObject(String key, StorageCallContext ctx) {
        HttpResponse<byte[]> resp = executeWithRetry("HEAD", "PRIVATE", cjProperties.getStorage().getR2PrivateBucket(), key, new byte[0], null, ctx);
        return resp.statusCode() >= 200 && resp.statusCode() < 300;
    }

    @Override
    public void deletePrivateObject(String key, StorageCallContext ctx) {
        executeWithRetry("DELETE", "PRIVATE", cjProperties.getStorage().getR2PrivateBucket(), key, new byte[0], null, ctx);
    }

    @Override
    public void putPublicDisplayObject(String key, byte[] bytes, String contentType, StorageCallContext ctx) {
        executeWithRetry("PUT", "PUBLIC_DISPLAY", cjProperties.getStorage().getR2PublicBucket(), key, bytes, contentType, ctx);
    }

    @Override
    public Optional<byte[]> getPublicDisplayObject(String key, StorageCallContext ctx) {
        HttpResponse<byte[]> resp = executeWithRetry("GET", "PUBLIC_DISPLAY", cjProperties.getStorage().getR2PublicBucket(), key, new byte[0], null, ctx);
        if (resp.statusCode() == 404) {
            return Optional.empty();
        }
        return Optional.ofNullable(resp.body());
    }

    @Override
    public boolean existsPublicDisplayObject(String key, StorageCallContext ctx) {
        HttpResponse<byte[]> resp = executeWithRetry("HEAD", "PUBLIC_DISPLAY", cjProperties.getStorage().getR2PublicBucket(), key, new byte[0], null, ctx);
        return resp.statusCode() >= 200 && resp.statusCode() < 300;
    }

    @Override
    public void deletePublicDisplayObject(String key, StorageCallContext ctx) {
        executeWithRetry("DELETE", "PUBLIC_DISPLAY", cjProperties.getStorage().getR2PublicBucket(), key, new byte[0], null, ctx);
    }

    private HttpResponse<byte[]> executeWithRetry(
            String method,
            String bucketRole,
            String bucket,
            String objectKey,
            byte[] payload,
            String contentType,
            StorageCallContext ctx
    ) {
        CjProperties.Storage cfg = cjProperties.getStorage();
        int maxRetries = Math.max(0, cfg.getR2MaxRetries());
        long timeoutMs = Math.max(200L, cfg.getR2TimeoutMs());
        StorageCallContext safeCtx = ctx == null ? StorageCallContext.of(null, null, null, method) : ctx;

        RuntimeException lastException = null;
        for (int attempt = 1; attempt <= maxRetries + 1; attempt++) {
            long startNs = System.nanoTime();
            try {
                HttpRequest req = buildSignedRequest(method, bucket, objectKey, payload, contentType, timeoutMs);
                HttpResponse<byte[]> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofByteArray());
                long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
                int status = resp.statusCode();
                boolean acceptable = (status >= 200 && status < 300)
                        || (status == 404 && ("GET".equals(method) || "HEAD".equals(method) || "DELETE".equals(method)));

                recordExternalCallLog(safeCtx, method, bucketRole, objectKey, status, durationMs, attempt, acceptable, null, null);
                if (acceptable) {
                    return resp;
                }
                if (status >= 500 && attempt <= maxRetries) {
                    log.warn("R2 调用返回 5xx 将重试: traceId={}, op={}, key={}, status={}, attempt={}",
                            safeCtx.traceId(), method, objectKey, status, attempt);
                    continue;
                }
                throw new IllegalStateException("R2 对象存储返回异常状态码 HTTP " + status);
            } catch (Exception ex) {
                long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
                String safeReason = sanitizeError(ex.getMessage());
                recordExternalCallLog(safeCtx, method, bucketRole, objectKey, 0, durationMs, attempt, false, ex.getClass().getSimpleName(), safeReason);
                lastException = (ex instanceof RuntimeException re) ? re : new IllegalStateException("R2 对象存储调用失败: " + safeReason, ex);
                if (ex instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                    throw lastException;
                }
                if (attempt <= maxRetries) {
                    log.warn("R2 调用异常将重试: traceId={}, op={}, key={}, attempt={}, errorType={}, reason={}",
                            safeCtx.traceId(), method, objectKey, attempt, ex.getClass().getSimpleName(), safeReason);
                }
            }
        }
        throw lastException != null ? lastException : new IllegalStateException("R2 对象存储调用失败");
    }

    private HttpRequest buildSignedRequest(
            String method,
            String bucket,
            String objectKey,
            byte[] payload,
            String contentType,
            long timeoutMs
    ) throws Exception {
        CjProperties.Storage cfg = cjProperties.getStorage();
        String endpoint = cfg.getR2Endpoint().replaceAll("/+$", "");
        String encodedPath = "/" + encodeSegment(bucket) + "/" + encodeKeyPath(objectKey);
        URI uri = URI.create(endpoint + encodedPath);
        String hostHeader = uri.getPort() > 0 ? uri.getHost() + ":" + uri.getPort() : uri.getHost();

        Instant now = Instant.now();
        String amzDate = AMZ_DATE_FMT.format(now);
        String dateStamp = DATE_STAMP_FMT.format(now);
        String payloadHash = sha256Hex(payload == null ? new byte[0] : payload);

        String canonicalHeaders = "host:" + hostHeader + "\n"
                + "x-amz-content-sha256:" + payloadHash + "\n"
                + "x-amz-date:" + amzDate + "\n";
        String signedHeaders = "host;x-amz-content-sha256;x-amz-date";
        String canonicalRequest = method + "\n"
                + encodedPath + "\n"
                + "\n"
                + canonicalHeaders + "\n"
                + signedHeaders + "\n"
                + payloadHash;

        String region = (cfg.getR2Region() == null || cfg.getR2Region().isBlank()) ? "auto" : cfg.getR2Region().trim();
        String scope = dateStamp + "/" + region + "/s3/aws4_request";
        String stringToSign = "AWS4-HMAC-SHA256\n"
                + amzDate + "\n"
                + scope + "\n"
                + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));

        byte[] signingKey = deriveSigningKey(cfg.getR2SecretAccessKey() == null ? "" : cfg.getR2SecretAccessKey(), dateStamp, region, "s3");
        String signature = HexFormat.of().formatHex(hmacSha256(signingKey, stringToSign));
        String accessKey = cfg.getR2AccessKeyId() == null ? "" : cfg.getR2AccessKeyId();
        String authHeader = "AWS4-HMAC-SHA256 Credential=" + accessKey + "/" + scope
                + ", SignedHeaders=" + signedHeaders
                + ", Signature=" + signature;

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofMillis(timeoutMs))
                .header("x-amz-date", amzDate)
                .header("x-amz-content-sha256", payloadHash)
                .header("Authorization", authHeader);

        if (contentType != null && !contentType.isBlank()) {
            builder.header("Content-Type", contentType);
        }

        return switch (method) {
            case "PUT" -> builder.PUT(HttpRequest.BodyPublishers.ofByteArray(payload == null ? new byte[0] : payload)).build();
            case "DELETE" -> builder.DELETE().build();
            case "HEAD" -> builder.method("HEAD", HttpRequest.BodyPublishers.noBody()).build();
            default -> builder.GET().build();
        };
    }

    private void recordExternalCallLog(
            StorageCallContext ctx,
            String method,
            String bucketRole,
            String objectKey,
            int httpStatus,
            long durationMs,
            int attempt,
            boolean success,
            String errorType,
            String errorMessage
    ) {
        // 严格脱敏：仅记录 traceId、桶角色、对象键、状态码、耗时与业务主键，绝不记录密钥、签名或原始 Authorization 头
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("traceId", ctx.traceId());
        detail.put("operation", ctx.operation());
        detail.put("httpMethod", method);
        detail.put("bucketRole", bucketRole);
        detail.put("objectKey", objectKey);
        detail.put("httpStatus", httpStatus);
        detail.put("durationMs", durationMs);
        detail.put("attempt", attempt);
        detail.put("success", success);
        if (errorType != null) {
            detail.put("errorType", errorType);
        }
        if (errorMessage != null) {
            detail.put("errorMessage", errorMessage);
        }
        log.info("R2 外部存储调用记录: traceId={}, op={}, method={}, bucketRole={}, assetId={}, siteId={}, status={}, durationMs={}, attempt={}, success={}",
                ctx.traceId(), ctx.operation(), method, bucketRole, ctx.assetId(), ctx.siteId(), httpStatus, durationMs, attempt, success);
        try {
            auditLogService.record(
                    null,
                    "R2_STORAGE_CALL",
                    ctx.workspaceId(),
                    ctx.siteId(),
                    "MEDIA_ASSET",
                    ctx.assetId() == null ? "" : String.valueOf(ctx.assetId()),
                    success ? "OK" : (errorType == null ? "HTTP_" + httpStatus : errorType),
                    detail
            );
        } catch (Exception ignored) {
            // 外部调用审计落库失败不阻断主流程
        }
    }

    private String sanitizeError(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String sanitized = raw;
        CjProperties.Storage cfg = cjProperties.getStorage();
        if (cfg.getR2AccessKeyId() != null && !cfg.getR2AccessKeyId().isBlank()) {
            sanitized = sanitized.replace(cfg.getR2AccessKeyId(), "***REDACTED_AK***");
        }
        if (cfg.getR2SecretAccessKey() != null && !cfg.getR2SecretAccessKey().isBlank()) {
            sanitized = sanitized.replace(cfg.getR2SecretAccessKey(), "***REDACTED_SK***");
        }
        sanitized = sanitized.replaceAll("(?i)(Signature|Credential|Authorization)=[^,\\s&]+", "$1=***REDACTED***");
        return sanitized.length() > 300 ? sanitized.substring(0, 300) : sanitized;
    }

    private static String encodeKeyPath(String key) {
        return Arrays.stream(key.replaceAll("^/+", "").split("/"))
                .map(R2S3MediaObjectStorage::encodeSegment)
                .collect(Collectors.joining("/"));
    }

    private static String encodeSegment(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20").replace("*", "%2A").replace("%7E", "~");
    }

    private static byte[] deriveSigningKey(String secretKey, String dateStamp, String region, String service) throws Exception {
        byte[] kDate = hmacSha256(("AWS4" + secretKey).getBytes(StandardCharsets.UTF_8), dateStamp);
        byte[] kRegion = hmacSha256(kDate, region);
        byte[] kService = hmacSha256(kRegion, service);
        return hmacSha256(kService, "aws4_request");
    }

    private static byte[] hmacSha256(byte[] key, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256Hex(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(md.digest(data));
    }
}
