package com.aolo.account.merchant.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.dto.StoreCreateDTO;
import com.aolo.account.merchant.dto.StoreUpdateDTO;
import com.aolo.account.merchant.service.MerchantPermissionService;
import com.aolo.account.merchant.service.StoreService;
import com.aolo.account.merchant.vo.StoreVO;
import com.aolo.common.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家店铺接口。
 */
@Tag(name = "商家店铺")
@RestController
@RequestMapping("/api/merchant/store")
public class MerchantStoreController {

    private final StoreService storeService;
    private final StpLogic merchantStpLogic;

    public MerchantStoreController(StoreService storeService,
                                   @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.storeService = storeService;
        this.merchantStpLogic = merchantStpLogic;
    }

    @Operation(summary = "查询当前商家店铺")
    @GetMapping
    public R<StoreVO> get() {
        return R.ok(storeService.getStore(merchantStpLogic.getLoginIdAsLong()));
    }

    @Operation(summary = "创建店铺")
    @PostMapping
    public R<StoreVO> create(@Valid @RequestBody StoreCreateDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.STORE_MANAGE);
        return R.ok(storeService.create(merchantStpLogic.getLoginIdAsLong(), dto));
    }

    @Operation(summary = "修改店铺")
    @PutMapping
    public R<Void> update(@Valid @RequestBody StoreUpdateDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.STORE_MANAGE);
        storeService.update(merchantStpLogic.getLoginIdAsLong(), dto);
        return R.ok();
    }
}
