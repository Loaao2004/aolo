package com.aolo.product.file.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.response.R;
import com.aolo.product.file.service.FileStorageService;
import com.aolo.product.file.vo.FileUploadVO;
import com.aolo.product.port.MerchantAccessPort;
import com.aolo.product.port.MerchantPermissions;
import com.aolo.product.port.dto.MerchantUserInfo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Qualifier;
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
    private final MerchantAccessPort merchantAccessPort;
    private final StpLogic merchantStpLogic;

    public MerchantFileController(FileStorageService fileStorageService,
                                  MerchantAccessPort merchantAccessPort,
                                  @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.fileStorageService = fileStorageService;
        this.merchantAccessPort = merchantAccessPort;
        this.merchantStpLogic = merchantStpLogic;
    }

    @Operation(summary = "上传图片")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<FileUploadVO> upload(@RequestParam("file") MultipartFile file,
                                  @RequestParam(defaultValue = "product") String bizType) {
        merchantStpLogic.checkPermission(MerchantPermissions.FILE_UPLOAD);
        MerchantUserInfo user = merchantAccessPort.requireActiveUser(merchantStpLogic.getLoginIdAsLong());
        return R.ok(fileStorageService.store(file, bizType, user.getMerchantId()));
    }
}
