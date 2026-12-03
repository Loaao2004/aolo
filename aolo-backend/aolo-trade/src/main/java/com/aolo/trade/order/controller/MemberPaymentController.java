package com.aolo.trade.order.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.response.R;
import com.aolo.trade.order.service.OrderService;
import com.aolo.trade.order.vo.PaymentInfoVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 买家支付信息接口。
 */
@Tag(name = "买家支付")
@RestController
@RequestMapping("/api/member/payments")
public class MemberPaymentController {

    private final OrderService orderService;
    private final StpLogic memberStpLogic;

    public MemberPaymentController(OrderService orderService,
                                   @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.orderService = orderService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "查询订单支付信息")
    @GetMapping("/{orderNo}")
    public R<PaymentInfoVO> info(@PathVariable String orderNo) {
        return R.ok(orderService.paymentInfo(memberStpLogic.getLoginIdAsLong(), orderNo));
    }
}
