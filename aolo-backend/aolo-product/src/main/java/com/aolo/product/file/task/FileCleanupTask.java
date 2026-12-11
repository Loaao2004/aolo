package com.aolo.product.file.task;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * 清理 uploads/product 下超过保留期、且未被商品引用的图片。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.file.storage-type", havingValue = "local", matchIfMissing = true)
public class FileCleanupTask {

    private final JdbcTemplate jdbcTemplate;
    private final Path root;
    private final boolean enabled;
    private final int retentionDays;

    public FileCleanupTask(JdbcTemplate jdbcTemplate,
                           @Value("${app.file.upload-dir:./uploads}") String uploadDir,
                           @Value("${app.file.cleanup-enabled:true}") boolean enabled,
                           @Value("${app.file.cleanup-days:30}") int retentionDays) {
        this.jdbcTemplate = jdbcTemplate;
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.enabled = enabled;
        this.retentionDays = retentionDays;
    }

    /**
     * 每天 03:30 执行，只扫描商品图片目录，避免误删其他业务文件。
     */
    @Scheduled(cron = "0 30 3 * * ?")
    public void cleanup() {
        if (!enabled) {
            return;
        }
        Path productDir = root.resolve("product");
        if (!Files.isDirectory(productDir)) {
            return;
        }
        Instant cutoff = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
        AtomicInteger deleted = new AtomicInteger();
        try (Stream<Path> files = Files.walk(productDir)) {
            files.filter(Files::isRegularFile).forEach(path -> {
                try {
                    if (!Files.getLastModifiedTime(path).toInstant().isBefore(cutoff)) {
                        return;
                    }
                    String relative = root.relativize(path).toString().replace('\\', '/');
                    if (isReferenced(relative)) {
                        return;
                    }
                    Files.deleteIfExists(path);
                    deleted.incrementAndGet();
                } catch (IOException e) {
                    log.warn("清理上传文件失败: {}", path, e);
                }
            });
        } catch (IOException e) {
            log.error("扫描上传目录失败: {}", productDir, e);
            return;
        }
        if (deleted.get() > 0) {
            log.info("清理未引用上传文件 {} 个，保留期 {} 天", deleted.get(), retentionDays);
        }
    }

    private boolean isReferenced(String relativePath) {
        String pattern = "%" + relativePath + "%";
        Integer productCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product WHERE deleted = 0 "
                        + "AND (main_image LIKE ? OR detail_html LIKE ?)",
                Integer.class, pattern, pattern);
        if (productCount != null && productCount > 0) {
            return true;
        }
        Integer imageCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_image WHERE url LIKE ?",
                Integer.class, pattern);
        return imageCount != null && imageCount > 0;
    }
}
