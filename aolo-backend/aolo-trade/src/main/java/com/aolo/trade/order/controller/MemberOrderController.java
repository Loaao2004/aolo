package com.aolo.trade.order.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.order.dto.OrderCreateDTO;
import com.aolo.trade.order.service.OrderService;
import com.aolo.trade.order.vo.OrderCreateVO;
import com.aolo.trade.order.vo.OrderMainVO;
import com.aolo.trade.order.vo.OrderPayVO;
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
 * 买家订单接口。
 */
@Tag(name = "买家订单")
@RestController
@RequestMapping("/api/member/orders")
public class MemberOrderController {

    private final OrderService orderService;
    private final StpLogic memberStpLogic;

    public MemberOrderController(OrderService orderService,
                                 @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.orderService = orderService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "购物车结算下单")
    @PostMapping
    @com.aolo.common.ratelimit.RateLimit(name = "order-create", limit = 60, windowSeconds = 60)
    public R<OrderCreateVO> create(@Valid @RequestBody OrderCreateDTO dto) {
        return R.ok(orderService.create(memberStpLogic.getLoginIdAsLong(), dto));
    }

    @Operation(summary = "买家订单列表")
    @GetMapping
    public R<PageResult<OrderMainVO>> page(@RequestParam(required = false) String status,
                                           PageQuery pageQuery) {
        return R.ok(orderService.page(memberStpLogic.getLoginIdAsLong(), status, pageQuery));
    }

    @Operation(summary = "买家订单详情")
    @GetMapping("/{orderNo}")
    public R<OrderMainVO> detail(@PathVariable String orderNo) {
        return R.ok(orderService.detail(memberStpLogic.getLoginIdAsLong(), orderNo));
    }

    @Operation(summary = "取消未支付订单")
    @PostMapping("/{orderNo}/cancel")
    public R<Void> cancel(@PathVariable String orderNo) {
        orderService.cancel(memberStpLogic.getLoginIdAsLong(), orderNo);
        return R.ok();
    }

    @Operation(summary = "Mock 支付")
    @PostMapping("/{orderNo}/pay")
    public R<OrderPayVO> pay(@PathVariable String orderNo) {
        return R.ok(orderService.pay(memberStpLogic.getLoginIdAsLong(), orderNo));
    }

    @Operation(summary = "买家确认收货")
    @PostMapping("/{orderNo}/subs/{subOrderNo}/confirm")
    public R<Void> confirmReceipt(@PathVariable String orderNo,
                                  @PathVariable String subOrderNo) {
        orderService.confirmReceipt(memberStpLogic.getLoginIdAsLong(), orderNo, subOrderNo);
        return R.ok();
    }
}
