package com.aolo.auth.config;

import com.aolo.account.platform.entity.PlatformUser;
import com.aolo.account.platform.mapper.PlatformUserMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 开发/容器环境平台超级管理员种子账号。
 * 仅在 platform_user 表为空时创建，避免覆盖已有账号。
 */
@Slf4j
@Component
@Profile({"dev", "docker"})
public class PlatformAdminInitializer implements ApplicationRunner {

    private final PlatformUserMapper platformUserMapper;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.platform.admin-password:admin123}")
    private String adminPassword;

    public PlatformAdminInitializer(PlatformUserMapper platformUserMapper,
                                    PasswordEncoder passwordEncoder) {
        this.platformUserMapper = platformUserMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        Long count = platformUserMapper.selectCount(null);
        if (count != null && count > 0) {
            return;
        }

        PlatformUser user = new PlatformUser();
        user.setUsername("admin");
        user.setPassword(passwordEncoder.encode(adminPassword));
        user.setRoleKey("SUPER_ADMIN");
        user.setStatus("NORMAL");
        try {
            platformUserMapper.insert(user);
            log.info("平台超级管理员初始化完成：username=admin");
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // 多实例同时首次启动时可能并发插入，唯一键冲突视为其他实例已初始化
            log.info("平台超级管理员已由其他实例初始化，跳过");
        }
    }
}
