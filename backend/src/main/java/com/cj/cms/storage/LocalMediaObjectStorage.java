package com.cj.cms.storage;

import com.cj.cms.common.BusinessException;
import com.cj.cms.config.CjProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;

/**
 * 本地磁盘媒体对象存储实现（默认单机模式与 R2 试点本地双写回退底座，Issue #78）。
 */
@Component
public class LocalMediaObjectStorage implements MediaObjectStorage {

    private static final String PUBLIC_DISPLAY_DIR = "_published_display";
    private final CjProperties cjProperties;

    public LocalMediaObjectStorage(CjProperties cjProperties) {
        this.cjProperties = cjProperties;
    }

    @Override
    public void putPrivateObject(String key, byte[] bytes, String contentType, StorageCallContext ctx) {
        writeBytes(resolveSafePath(key), bytes);
    }

    @Override
    public Optional<byte[]> getPrivateObject(String key, StorageCallContext ctx) {
        Path p = resolveSafePath(key);
        if (!Files.exists(p)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(p));
        } catch (IOException ex) {
            throw new IllegalStateException("读取本地私有媒体失败: " + key, ex);
        }
    }

    @Override
    public boolean existsPrivateObject(String key, StorageCallContext ctx) {
        return Files.exists(resolveSafePath(key));
    }

    @Override
    public void deletePrivateObject(String key, StorageCallContext ctx) {
        deleteQuietly(resolveSafePath(key));
    }

    @Override
    public void putPublicDisplayObject(String key, byte[] bytes, String contentType, StorageCallContext ctx) {
        writeBytes(resolveSafePath(PUBLIC_DISPLAY_DIR + "/" + key), bytes);
    }

    @Override
    public Optional<byte[]> getPublicDisplayObject(String key, StorageCallContext ctx) {
        Path p = resolveSafePath(PUBLIC_DISPLAY_DIR + "/" + key);
        if (!Files.exists(p)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(p));
        } catch (IOException ex) {
            throw new IllegalStateException("读取本地公开展示图失败: " + key, ex);
        }
    }

    @Override
    public boolean existsPublicDisplayObject(String key, StorageCallContext ctx) {
        return Files.exists(resolveSafePath(PUBLIC_DISPLAY_DIR + "/" + key));
    }

    @Override
    public void deletePublicDisplayObject(String key, StorageCallContext ctx) {
        deleteQuietly(resolveSafePath(PUBLIC_DISPLAY_DIR + "/" + key));
    }

    private Path resolveSafePath(String storageKey) {
        Path root = Paths.get(cjProperties.getStorage().getLocalDir()).toAbsolutePath().normalize();
        Path resolved = root.resolve(storageKey).normalize();
        if (!resolved.startsWith(root)) {
            throw BusinessException.badRequest("非法的存储路径");
        }
        return resolved;
    }

    private void writeBytes(Path targetPath, byte[] bytes) {
        try {
            Path parent = targetPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(targetPath, bytes);
        } catch (IOException ex) {
            throw new IllegalStateException("写入本地媒体文件失败", ex);
        }
    }

    private void deleteQuietly(Path targetPath) {
        try {
            Files.deleteIfExists(targetPath);
        } catch (IOException ignored) {
        }
    }
}
