package com.aolo.product.file.service;

import com.aolo.product.file.vo.FileUploadVO;

/**
 * 文件存储抽象：本地磁盘 / 阿里云 OSS 可切换。
 */
public interface FileStorage {

    FileUploadVO store(byte[] bytes, String bizType, String extension, String contentType);
}
