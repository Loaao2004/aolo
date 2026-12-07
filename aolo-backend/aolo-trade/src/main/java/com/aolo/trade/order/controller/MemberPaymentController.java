package com.aolo.trade.order.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.response.R;
import com.aolo.trade.order.service.OrderService;
import com.aolo.trade.order.vo.PaymentInfoVO;
import com.aolo.trade.payment.dto.PaymentCreateDTO;
import com.aolo.trade.payment.service.PaymentService;
import com.aolo.trade.payment.vo.PaymentCreateVO;
import com.aolo.trade.payment.vo.PaymentStatusVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    private final PaymentService paymentService;
    private final StpLogic memberStpLogic;

    public MemberPaymentController(OrderService orderService,
                                   PaymentService paymentService,
                                   @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.orderService = orderService;
        this.paymentService = paymentService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "查询订单支付信息")
    @GetMapping("/{orderNo}")
    public R<PaymentInfoVO> info(@PathVariable String orderNo) {
        return R.ok(orderService.paymentInfo(memberStpLogic.getLoginIdAsLong(), orderNo));
    }

    @Operation(summary = "创建支付单并获取收银台地址")
    @PostMapping("/{orderNo}/create")
    public R<PaymentCreateVO> create(@PathVariable String orderNo,
                                     @RequestBody @Valid PaymentCreateDTO dto) {
        return R.ok(paymentService.create(memberStpLogic.getLoginIdAsLong(), orderNo, dto.getChannel()));
    }

    @Operation(summary = "查询支付状态")
    @GetMapping("/{orderNo}/status")
    public R<PaymentStatusVO> status(@PathVariable String orderNo) {
        return R.ok(paymentService.status(memberStpLogic.getLoginIdAsLong(), orderNo));
    }
}
