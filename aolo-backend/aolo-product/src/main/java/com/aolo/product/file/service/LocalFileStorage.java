package com.aolo.product.file.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.product.file.vo.FileUploadVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * 本地磁盘存储，默认实现。
 */
@Service
@ConditionalOnProperty(name = "app.file.storage-type", havingValue = "local", matchIfMissing = true)
public class LocalFileStorage implements FileStorage {

    private final Path root;
    private final String publicBase;

    public LocalFileStorage(@Value("${app.file.upload-dir:./uploads}") String uploadDir,
                            @Value("${app.file.public-base:}") String publicBase) {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.publicBase = publicBase == null ? "" : publicBase.replaceAll("/+$", "");
    }

    @Override
    public FileUploadVO store(byte[] bytes, String bizType, String extension, String contentType) {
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
            Files.write(target, bytes);
        } catch (IOException e) {
            throw new BizException(ErrorCode.SERVER_ERROR, "文件保存失败");
        }

        String url = publicBase.isEmpty()
                ? ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/uploads/").path(objectKey).toUriString()
                : publicBase + "/uploads/" + objectKey;
        return new FileUploadVO(url, objectKey, "LOCAL");
    }
}
