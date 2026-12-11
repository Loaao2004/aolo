package com.aolo.trade.payment.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.Payment;
import com.aolo.trade.order.mapper.PaymentMapper;
import com.aolo.trade.order.service.OrderService;
import com.aolo.trade.payment.entity.PaymentNotifyLog;
import com.aolo.trade.payment.gateway.PaymentCreateCommand;
import com.aolo.trade.payment.gateway.PaymentCreateResult;
import com.aolo.trade.payment.gateway.PaymentGateway;
import com.aolo.trade.payment.gateway.PaymentGatewayRegistry;
import com.aolo.trade.payment.gateway.PaymentQueryResult;
import com.aolo.trade.payment.mapper.PaymentNotifyLogMapper;
import com.aolo.trade.payment.vo.PaymentCreateVO;
import com.aolo.trade.payment.vo.PaymentStatusVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 支付下单、状态查询与渠道回调处理。
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private static final String CHANNEL_ALIPAY = "ALIPAY";
    private static final DateTimeFormatter ALIPAY_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final OrderService orderService;
    private final PaymentMapper paymentMapper;
    private final PaymentNotifyLogMapper notifyLogMapper;
    private final PaymentGatewayRegistry gatewayRegistry;
    private final ObjectMapper objectMapper;

    public PaymentService(OrderService orderService,
                          PaymentMapper paymentMapper,
                          PaymentNotifyLogMapper notifyLogMapper,
                          PaymentGatewayRegistry gatewayRegistry,
                          ObjectMapper objectMapper) {
        this.orderService = orderService;
        this.paymentMapper = paymentMapper;
        this.notifyLogMapper = notifyLogMapper;
        this.gatewayRegistry = gatewayRegistry;
        this.objectMapper = objectMapper;
    }

    /**
     * 创建（或复用）渠道支付单并返回收银台地址。
     */
    public PaymentCreateVO create(Long memberId, String orderNo, String channelCode) {
        String channel = channelCode == null ? "" : channelCode.trim().toUpperCase();
        PaymentGateway gateway = gatewayRegistry.get(channel);
        if (!gateway.enabled()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该支付渠道未开通");
        }

        OrderMain order = orderService.getPayableOrder(memberId, orderNo);
        if ("PAID".equals(order.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "订单已支付");
        }
        if (!"UNPAID".equals(order.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前订单不能支付");
        }

        Payment payment = paymentMapper.selectOne(new LambdaQueryWrapper<Payment>()
                .eq(Payment::getMainOrderId, order.getId())
                .eq(Payment::getChannel, channel)
                .eq(Payment::getStatus, "UNPAID")
                .orderByDesc(Payment::getId)
                .last("LIMIT 1"));
        if (payment == null) {
            payment = new Payment();
            payment.setPaymentNo(orderService.generatePaymentNo());
            payment.setMainOrderId(order.getId());
            payment.setAmount(order.getPayAmount());
            payment.setChannel(channel);
            payment.setStatus("UNPAID");
            paymentMapper.insert(payment);
        }

        PaymentCreateResult result = gateway.create(new PaymentCreateCommand(
                payment.getPaymentNo(), order.getOrderNo(),
                "Aolo订单-" + order.getOrderNo(), payment.getAmount()));
        return new PaymentCreateVO(payment.getPaymentNo(), channel, payment.getAmount(), result.getPayUrl());
    }

    /**
     * 收银台轮询支付状态。
     */
    public PaymentStatusVO status(Long memberId, String orderNo) {
        OrderMain order = orderService.getMemberOrder(memberId, orderNo);
        Payment latest = latestPayment(order.getId());

        // 主动查单补偿：本地开发没有公网 notify 时，轮询也能确认支付宝支付结果。
        if (latest != null
                && "UNPAID".equals(latest.getStatus())
                && CHANNEL_ALIPAY.equals(latest.getChannel())
                && "UNPAID".equals(order.getStatus())) {
            try {
                PaymentGateway gateway = gatewayRegistry.get(CHANNEL_ALIPAY);
                if (gateway.enabled()) {
                    PaymentQueryResult result = gateway.query(latest.getPaymentNo());
                    if ("TRADE_SUCCESS".equals(result.getTradeStatus())
                            || "TRADE_FINISHED".equals(result.getTradeStatus())) {
                        orderService.markPaidFromGateway(latest.getPaymentNo(),
                                result.getExternalTradeNo(), LocalDateTime.now());
                        order = orderService.getMemberOrder(memberId, orderNo);
                        latest = latestPayment(order.getId());
                    }
                }
            } catch (Exception e) {
                log.warn("主动查询支付宝支付状态失败，paymentNo={}", latest.getPaymentNo(), e);
            }
        }

        String status;
        if ("PAID".equals(order.getStatus()) || "COMPLETED".equals(order.getStatus())) {
            status = "PAID";
        } else if ("CLOSED".equals(order.getStatus())) {
            status = "CANCELLED";
        } else if (latest == null) {
            status = "UNPAID";
        } else {
            status = latest.getStatus();
        }
        return new PaymentStatusVO(orderNo, latest == null ? null : latest.getPaymentNo(),
                status, order.getPayTime());
    }

    private Payment latestPayment(Long orderId) {
        return paymentMapper.selectOne(new LambdaQueryWrapper<Payment>()
                .eq(Payment::getMainOrderId, orderId)
                .orderByDesc(Payment::getId)
                .last("LIMIT 1"));
    }

    /**
     * 处理支付宝异步通知，返回 success / failure 供支付宝判断是否重试。
     */
    public String handleAlipayNotify(Map<String, String> params) {
        PaymentNotifyLog notifyLog = new PaymentNotifyLog();
        notifyLog.setChannel(CHANNEL_ALIPAY);
        notifyLog.setPaymentNo(params.get("out_trade_no"));
        notifyLog.setExternalTradeNo(params.get("trade_no"));
        notifyLog.setNotifyStatus("RECEIVED");
        notifyLog.setRawBody(toJson(params));

        LocalDateTime now = LocalDateTime.now();
        try {
            PaymentGateway gateway = gatewayRegistry.get(CHANNEL_ALIPAY);
            if (!gateway.verifyNotify(params)) {
                return fail(notifyLog, "验签或应用身份校验失败");
            }

            String tradeStatus = params.get("trade_status");
            Payment payment = findPayment(params.get("out_trade_no"));
            if (payment == null) {
                return fail(notifyLog, "支付单不存在");
            }

            if ("TRADE_CLOSED".equals(tradeStatus)) {
                if ("UNPAID".equals(payment.getStatus())) {
                    payment.setStatus("CANCELLED");
                    payment.setNotifyTime(now);
                    paymentMapper.updateById(payment);
                }
                notifyLog.setNotifyStatus("IGNORED");
                notifyLog.setErrorMsg("交易已关闭");
                return "success";
            }
            if (!"TRADE_SUCCESS".equals(tradeStatus) && !"TRADE_FINISHED".equals(tradeStatus)) {
                notifyLog.setNotifyStatus("IGNORED");
                notifyLog.setErrorMsg("非支付成功状态：" + tradeStatus);
                return "success";
            }

            BigDecimal notifyAmount;
            try {
                notifyAmount = new BigDecimal(params.get("total_amount"));
            } catch (Exception e) {
                return fail(notifyLog, "通知金额格式错误");
            }
            if (payment.getAmount().compareTo(notifyAmount) != 0) {
                return fail(notifyLog, "通知金额与支付单不一致");
            }

            orderService.markPaidFromGateway(payment.getPaymentNo(), params.get("trade_no"),
                    parsePayTime(params.get("gmt_payment"), now));
            notifyLog.setNotifyStatus("PROCESSED");
            return "success";
        } catch (Exception e) {
            log.error("支付宝回调处理异常，paymentNo={}", params.get("out_trade_no"), e);
            return fail(notifyLog, e.getMessage());
        } finally {
            notifyLog.setUpdateTime(now);
            try {
                notifyLogMapper.insert(notifyLog);
            } catch (Exception e) {
                log.error("支付回调日志写入失败，paymentNo={}", notifyLog.getPaymentNo(), e);
            }
        }
    }

    private Payment findPayment(String paymentNo) {
        if (!StringUtils.hasText(paymentNo)) {
            return null;
        }
        return paymentMapper.selectOne(new LambdaQueryWrapper<Payment>()
                .eq(Payment::getPaymentNo, paymentNo));
    }

    private String fail(PaymentNotifyLog notifyLog, String message) {
        notifyLog.setNotifyStatus("FAILED");
        notifyLog.setErrorMsg(truncate(message));
        return "failure";
    }

    private LocalDateTime parsePayTime(String value, LocalDateTime fallback) {
        if (!StringUtils.hasText(value)) {
            return fallback;
        }
        try {
            return LocalDateTime.parse(value, ALIPAY_TIME_FORMATTER);
        } catch (Exception e) {
            return fallback;
        }
    }

    private String toJson(Map<String, String> params) {
        try {
            return objectMapper.writeValueAsString(params);
        } catch (JsonProcessingException e) {
            return String.valueOf(params);
        }
    }

    private String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }
}
