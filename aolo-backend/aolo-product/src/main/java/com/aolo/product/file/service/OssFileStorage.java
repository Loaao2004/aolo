package com.aolo.product.file.service;

import com.aliyun.oss.OSS;
import com.aliyun.oss.model.ObjectMetadata;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.product.file.config.OssProperties;
import com.aolo.product.file.vo.FileUploadVO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * 阿里云 OSS 存储，配置 app.file.storage-type=oss 后启用。
 */
@Service
@ConditionalOnProperty(name = "app.file.storage-type", havingValue = "oss")
public class OssFileStorage implements FileStorage {

    private final OSS ossClient;
    private final OssProperties properties;

    public OssFileStorage(OSS ossClient, OssProperties properties) {
        this.ossClient = ossClient;
        this.properties = properties;
    }

    @Override
    public FileUploadVO store(byte[] bytes, String bizType, String extension, String contentType) {
        String folder = "product".equals(bizType) ? "product" : "common";
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String objectKey = folder + "/" + date + "/"
                + UUID.randomUUID().toString().replace("-", "") + "." + extension;

        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(bytes.length);
        metadata.setContentType(contentType);
        try {
            ossClient.putObject(properties.getBucketName(), objectKey,
                    new ByteArrayInputStream(bytes), metadata);
        } catch (RuntimeException e) {
            throw new BizException(ErrorCode.SERVER_ERROR, "文件上传失败");
        }

        String url;
        if (StringUtils.hasText(properties.getPublicBase())) {
            url = properties.getPublicBase().replaceAll("/+$", "") + "/" + objectKey;
        } else {
            String endpoint = properties.getEndpoint().replaceFirst("^https?://", "");
            url = "https://" + properties.getBucketName() + "." + endpoint + "/" + objectKey;
        }
        return new FileUploadVO(url, objectKey, "OSS");
    }
}
