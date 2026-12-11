package com.aolo.product.file.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 阿里云 OSS 配置，对应 app.file.oss.*。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.file.oss")
public class OssProperties {

    private String endpoint;
    private String accessKeyId;
    private String accessKeySecret;
    private String bucketName;
    /** 可选 CDN/自定义域名，配置后优先用它拼接访问地址。 */
    private String publicBase;
}
