package com.aolo.product.file.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.response.R;
import com.aolo.product.file.service.FileStorageService;
import com.aolo.product.file.vo.FileUploadVO;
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
 * 会员文件上传接口（头像等）；Phase 3.4 起随文件能力迁入商品域（product-service）。
 */
@Tag(name = "会员文件")
@RestController
@RequestMapping("/api/member/files")
public class MemberFileController {

    private final FileStorageService fileStorageService;
    private final StpLogic memberStpLogic;

    public MemberFileController(FileStorageService fileStorageService,
                                @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.fileStorageService = fileStorageService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "上传头像")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<FileUploadVO> uploadAvatar(@RequestParam("file") MultipartFile file) {
        Long memberId = memberStpLogic.getLoginIdAsLong();
        return R.ok(fileStorageService.store(file, "avatar", memberId));
    }
}
