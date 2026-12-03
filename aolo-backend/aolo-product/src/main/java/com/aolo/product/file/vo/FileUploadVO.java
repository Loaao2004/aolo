package com.aolo.product.file.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 文件上传结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FileUploadVO {

    private String url;
    private String objectKey;
    private String storageType;
}
