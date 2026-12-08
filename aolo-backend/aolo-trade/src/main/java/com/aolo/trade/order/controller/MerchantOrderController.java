package com.aolo.trade.order.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.service.MerchantPermissionService;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.order.dto.OrderShipDTO;
import com.aolo.trade.order.service.MerchantOrderService;
import com.aolo.trade.order.vo.MerchantOrderVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家订单接口。
 */
@Tag(name = "商家订单")
@RestController
@RequestMapping("/api/merchant/orders")
public class MerchantOrderController {

    private final MerchantOrderService merchantOrderService;
    private final StpLogic merchantStpLogic;

    public MerchantOrderController(MerchantOrderService merchantOrderService,
                                   @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.merchantOrderService = merchantOrderService;
        this.merchantStpLogic = merchantStpLogic;
    }

    @Operation(summary = "商家订单列表")
    @GetMapping
    public R<PageResult<MerchantOrderVO>> page(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String keyword,
                                               PageQuery pageQuery) {
        return R.ok(merchantOrderService.page(merchantStpLogic.getLoginIdAsLong(), status, keyword, pageQuery));
    }

    @Operation(summary = "商家订单详情")
    @GetMapping("/{subOrderNo}")
    public R<MerchantOrderVO> detail(@PathVariable String subOrderNo) {
        return R.ok(merchantOrderService.detail(merchantStpLogic.getLoginIdAsLong(), subOrderNo));
    }

    @Operation(summary = "商家发货")
    @PostMapping("/{subOrderNo}/ship")
    public R<Void> ship(@PathVariable String subOrderNo,
                        @Valid @RequestBody OrderShipDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.ORDER_SHIP);
        merchantOrderService.ship(merchantStpLogic.getLoginIdAsLong(), subOrderNo, dto);
        return R.ok();
    }
}
