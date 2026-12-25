package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.config.CjProperties;
import com.cj.cms.entity.PlatformAdmin;
import com.cj.cms.mapper.PlatformAdminMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;

/**
 * 默认平台管理员幂等初始化器。
 * 首次启动且管理员不存在时自动创建，后续重启或并发启动不会重复创建，也不影响已有企业工作空间及积分。
 */
@Component
public class PlatformAdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PlatformAdminInitializer.class);

    private final PlatformAdminMapper platformAdminMapper;
    private final PasswordEncoder passwordEncoder;
    private final CjProperties cjProperties;

    public PlatformAdminInitializer(
            PlatformAdminMapper platformAdminMapper,
            PasswordEncoder passwordEncoder,
            CjProperties cjProperties
    ) {
        this.platformAdminMapper = platformAdminMapper;
        this.passwordEncoder = passwordEncoder;
        this.cjProperties = cjProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String username = cjProperties.getBootstrap().getAdminUsername().trim().toLowerCase(Locale.ROOT);
        PlatformAdmin existing = platformAdminMapper.selectOne(
                new LambdaQueryWrapper<PlatformAdmin>()
                        .eq(PlatformAdmin::getUsername, username)
                        .last("LIMIT 1")
        );
        if (existing != null) {
            return;
        }
        PlatformAdmin admin = new PlatformAdmin();
        admin.setUsername(username);
        admin.setDisplayName(cjProperties.getBootstrap().getAdminDisplayName());
        admin.setPasswordHash(passwordEncoder.encode(cjProperties.getBootstrap().getAdminPassword()));
        admin.setStatus("ACTIVE");
        admin.setCreateUserId(0L);
        admin.setUpdateUserId(0L);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        admin.setCreateTime(now);
        admin.setUpdateTime(now);
        admin.setIsDeleted(0);
        try {
            platformAdminMapper.insert(admin);
            log.info("已初始化默认平台管理员账号: {}", username);
        } catch (DuplicateKeyException ignored) {
            // 并发启动时由唯一索引兜底
        }
    }
}
