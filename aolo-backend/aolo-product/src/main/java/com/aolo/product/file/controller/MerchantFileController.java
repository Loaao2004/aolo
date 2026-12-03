package com.aolo.product.file.controller;

import com.aolo.common.response.R;
import com.aolo.product.file.service.FileStorageService;
import com.aolo.product.file.vo.FileUploadVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 商家文件上传接口。
 */
@Tag(name = "商家文件")
@RestController
@RequestMapping("/api/merchant/files")
public class MerchantFileController {

    private final FileStorageService fileStorageService;

    public MerchantFileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @Operation(summary = "上传图片")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<FileUploadVO> upload(@RequestParam("file") MultipartFile file,
                                  @RequestParam(defaultValue = "product") String bizType) {
        return R.ok(fileStorageService.store(file, bizType));
    }
}
