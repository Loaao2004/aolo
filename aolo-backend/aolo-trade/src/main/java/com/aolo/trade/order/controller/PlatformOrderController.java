package com.aolo.trade.order.controller;

import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.order.dto.PlatformOrderCloseDTO;
import com.aolo.trade.order.service.PlatformOrderService;
import com.aolo.trade.order.vo.OrderMainVO;
import com.aolo.trade.order.vo.PlatformOrderVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台订单监管接口（只读）。
 */
@Tag(name = "平台订单监管")
@RestController
@RequestMapping("/api/platform/orders")
public class PlatformOrderController {

    private final PlatformOrderService platformOrderService;

    public PlatformOrderController(PlatformOrderService platformOrderService) {
        this.platformOrderService = platformOrderService;
    }

    @Operation(summary = "平台订单列表")
    @GetMapping
    public R<PageResult<PlatformOrderVO>> page(@RequestParam(required = false) String status,
                                               @RequestParam(required = false) String orderNo,
                                               @RequestParam(required = false) Long storeId,
                                               PageQuery pageQuery) {
        return R.ok(platformOrderService.page(status, orderNo, storeId, pageQuery));
    }

    @Operation(summary = "平台订单详情")
    @GetMapping("/{orderNo}")
    public R<OrderMainVO> detail(@PathVariable String orderNo) {
        return R.ok(platformOrderService.detail(orderNo));
    }

    @Operation(summary = "平台强制关闭子订单")
    @PostMapping("/{orderNo}/subs/{subOrderNo}/close")
    public R<Void> closeSubOrder(@PathVariable String orderNo,
                                 @PathVariable String subOrderNo,
                                 @Valid @RequestBody(required = false) PlatformOrderCloseDTO dto) {
        platformOrderService.closeSubOrder(orderNo, subOrderNo, dto == null ? null : dto.getReason());
        return R.ok();
    }
}
