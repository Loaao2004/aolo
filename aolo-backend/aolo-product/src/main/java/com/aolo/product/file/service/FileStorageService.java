package com.aolo.product.file.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.product.file.vo.FileUploadVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.UUID;

/**
 * 本地文件存储。
 */
@Service
public class FileStorageService {

    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024L;
    private static final String UPLOAD_QUOTA_PREFIX = "aolo:upload:daily:";
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp");
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "jpg", "jpeg", "png", "webp");

    private final Path root;
    private final String publicBase;
    private final StringRedisTemplate redisTemplate;
    private final int dailyUploadLimit;

    public FileStorageService(@Value("${app.file.upload-dir:./uploads}") String uploadDir,
                              @Value("${app.file.public-base:}") String publicBase,
                              @Value("${app.file.daily-upload-limit:100}") int dailyUploadLimit,
                              StringRedisTemplate redisTemplate) {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.publicBase = publicBase == null ? "" : publicBase.replaceAll("/+$", "");
        this.dailyUploadLimit = dailyUploadLimit;
        this.redisTemplate = redisTemplate;
    }

    public FileUploadVO store(MultipartFile file, String bizType, Long merchantId) {
        String quotaKey = acquireQuota(merchantId);
        try {
            return doStore(file, bizType);
        } catch (RuntimeException e) {
            releaseQuota(quotaKey);
            throw e;
        }
    }

    private FileUploadVO doStore(MultipartFile file, String bizType) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择要上传的文件");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BizException(ErrorCode.BAD_REQUEST, "文件不能超过 5MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅支持 jpg、png、webp 图片");
        }
        String originalName = StringUtils.cleanPath(
                file.getOriginalFilename() == null ? "" : file.getOriginalFilename());
        String extension = extension(originalName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "文件扩展名不支持");
        }

        String folder = "product".equals(bizType) ? "product" : "common";
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String objectKey = folder + "/" + date + "/"
                + UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path target = root.resolve(objectKey).normalize();
        if (!target.startsWith(root)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "非法文件路径");
        }

        try {
            Files.createDirectories(target.getParent());
            file.transferTo(target);
        } catch (IOException e) {
            throw new BizException(ErrorCode.SERVER_ERROR, "文件保存失败");
        }

        String url = publicBase.isEmpty()
                ? ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/uploads/").path(objectKey).toUriString()
                : publicBase + "/uploads/" + objectKey;
        return new FileUploadVO(url, objectKey, "LOCAL");
    }

    private String acquireQuota(Long merchantId) {
        if (dailyUploadLimit <= 0 || merchantId == null) {
            return null;
        }
        String key = UPLOAD_QUOTA_PREFIX + merchantId + ":" + LocalDate.now();
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, Duration.ofDays(2));
        }
        if (count != null && count > dailyUploadLimit) {
            redisTemplate.opsForValue().decrement(key);
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "今日上传次数已达上限（" + dailyUploadLimit + " 次）");
        }
        return key;
    }

    private void releaseQuota(String quotaKey) {
        if (quotaKey != null) {
            redisTemplate.opsForValue().decrement(quotaKey);
        }
    }

    private String extension(String filename) {
        int index = filename.lastIndexOf('.');
        if (index < 0 || index == filename.length() - 1) {
            return "";
        }
        return filename.substring(index + 1).toLowerCase();
    }
}
