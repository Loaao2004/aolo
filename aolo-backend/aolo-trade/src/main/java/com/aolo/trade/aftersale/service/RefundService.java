package com.aolo.trade.aftersale.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.product.spu.mapper.ProductSkuMapper;
import com.aolo.trade.aftersale.constant.AfterSaleStatus;
import com.aolo.trade.aftersale.entity.AfterSale;
import com.aolo.trade.aftersale.entity.AfterSaleItem;
import com.aolo.trade.aftersale.entity.RefundRecord;
import com.aolo.trade.aftersale.mapper.AfterSaleItemMapper;
import com.aolo.trade.aftersale.mapper.AfterSaleMapper;
import com.aolo.trade.aftersale.mapper.RefundRecordMapper;
import com.aolo.trade.commission.entity.CommissionRecord;
import com.aolo.trade.commission.mapper.CommissionRecordMapper;
import com.aolo.trade.fund.service.FundAccountService;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.entity.Payment;
import com.aolo.trade.order.entity.StockReservation;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.aolo.trade.order.mapper.PaymentMapper;
import com.aolo.trade.order.mapper.StockReservationMapper;
import com.aolo.trade.order.service.OrderService;
import com.aolo.trade.payment.gateway.PaymentGateway;
import com.aolo.trade.payment.gateway.PaymentGatewayRegistry;
import com.aolo.trade.payment.gateway.RefundCommand;
import com.aolo.trade.payment.gateway.RefundResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 渠道退款执行与售后完成处理。
 */
@Service
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final AfterSaleMapper afterSaleMapper;
    private final AfterSaleItemMapper afterSaleItemMapper;
    private final RefundRecordMapper refundRecordMapper;
    private final AfterSaleLogService afterSaleLogService;
    private final OrderMainMapper orderMainMapper;
    private final OrderSubMapper orderSubMapper;
    private final PaymentMapper paymentMapper;
    private final StockReservationMapper stockReservationMapper;
    private final ProductSkuMapper productSkuMapper;
    private final CommissionRecordMapper commissionRecordMapper;
    private final PaymentGatewayRegistry paymentGatewayRegistry;
    private final OrderService orderService;
    private final FundAccountService fundAccountService;

    public RefundService(AfterSaleMapper afterSaleMapper,
                         AfterSaleItemMapper afterSaleItemMapper,
                         RefundRecordMapper refundRecordMapper,
                         AfterSaleLogService afterSaleLogService,
                         OrderMainMapper orderMainMapper,
                         OrderSubMapper orderSubMapper,
                         PaymentMapper paymentMapper,
                         StockReservationMapper stockReservationMapper,
                         ProductSkuMapper productSkuMapper,
                         CommissionRecordMapper commissionRecordMapper,
                         PaymentGatewayRegistry paymentGatewayRegistry,
                         OrderService orderService,
                         FundAccountService fundAccountService) {
        this.afterSaleMapper = afterSaleMapper;
        this.afterSaleItemMapper = afterSaleItemMapper;
        this.refundRecordMapper = refundRecordMapper;
        this.afterSaleLogService = afterSaleLogService;
        this.orderMainMapper = orderMainMapper;
        this.orderSubMapper = orderSubMapper;
        this.paymentMapper = paymentMapper;
        this.stockReservationMapper = stockReservationMapper;
        this.productSkuMapper = productSkuMapper;
        this.commissionRecordMapper = commissionRecordMapper;
        this.paymentGatewayRegistry = paymentGatewayRegistry;
        this.orderService = orderService;
        this.fundAccountService = fundAccountService;
    }

    /**
     * 执行退款；按退款单号幂等，重复调用不会重复退款。
     */
    @Transactional
    public boolean refund(Long afterSaleId) {
        AfterSale afterSale = afterSaleMapper.selectById(afterSaleId);
        if (afterSale == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "售后单不存在");
        }
        if (AfterSaleStatus.COMPLETED.equals(afterSale.getStatus())) {
            return true;
        }
        if (!AfterSaleStatus.REFUNDING.equals(afterSale.getStatus())
                && !AfterSaleStatus.REFUND_FAILED.equals(afterSale.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前售后状态不能退款");
        }

        Payment payment = paymentMapper.selectOne(new LambdaQueryWrapper<Payment>()
                .eq(Payment::getMainOrderId, afterSale.getMainOrderId())
                .eq(Payment::getStatus, "PAID")
                .orderByDesc(Payment::getId)
                .last("LIMIT 1"));
        if (payment == null) {
            markFailed(afterSale, "原支付单不存在");
            return false;
        }

        RefundRecord record = refundRecordMapper.selectOne(new LambdaQueryWrapper<RefundRecord>()
                .eq(RefundRecord::getAfterSaleId, afterSaleId)
                .orderByDesc(RefundRecord::getId)
                .last("LIMIT 1"));
        if (record != null && "SUCCESS".equals(record.getStatus())) {
            return true;
        }
        if (record == null) {
            record = new RefundRecord();
            record.setRefundNo(orderService.generateRefundNo());
            record.setRequestNo(record.getRefundNo());
            record.setAfterSaleId(afterSaleId);
            record.setPaymentNo(payment.getPaymentNo());
            record.setChannel(payment.getChannel());
            record.setAmount(afterSale.getRefundAmount());
            record.setStatus("PENDING");
            record.setReason(afterSale.getReason());
            refundRecordMapper.insert(record);
        } else {
            record.setPaymentNo(payment.getPaymentNo());
            record.setChannel(payment.getChannel());
            record.setAmount(afterSale.getRefundAmount());
            record.setStatus("PENDING");
            record.setErrorMsg(null);
            refundRecordMapper.updateById(record);
        }

        RefundResult result;
        try {
            PaymentGateway gateway = paymentGatewayRegistry.get(payment.getChannel());
            result = gateway.refund(new RefundCommand(payment.getPaymentNo(), payment.getExternalTradeNo(),
                    record.getRequestNo(), afterSale.getRefundAmount(), afterSale.getReason()));
        } catch (Exception e) {
            log.error("渠道退款异常，afterSaleNo={}", afterSale.getAfterSaleNo(), e);
            result = RefundResult.failure(e.getMessage());
        }

        if (result == null || !result.isSuccess()) {
            String error = result == null ? "退款失败" : result.getErrorMsg();
            record.setStatus("FAILED");
            record.setErrorMsg(truncate(error));
            refundRecordMapper.updateById(record);
            markFailed(afterSale, error);
            return false;
        }

        record.setStatus("SUCCESS");
        record.setExternalRefundNo(result.getExternalRefundNo());
        record.setRefundTime(LocalDateTime.now());
        refundRecordMapper.updateById(record);
        completeRefund(afterSale, payment, record);
        return true;
    }

    private void markFailed(AfterSale afterSale, String error) {
        afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .set(AfterSale::getStatus, AfterSaleStatus.REFUND_FAILED));
        afterSaleLogService.log(afterSale.getId(), "SYSTEM", null, "REFUND_FAILED",
                AfterSaleStatus.REFUNDING, AfterSaleStatus.REFUND_FAILED, truncate(error));
    }

    private void completeRefund(AfterSale afterSale, Payment payment, RefundRecord record) {
        LocalDateTime now = LocalDateTime.now();
        int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .in(AfterSale::getStatus, AfterSaleStatus.REFUNDING, AfterSaleStatus.REFUND_FAILED)
                .set(AfterSale::getStatus, AfterSaleStatus.COMPLETED)
                .set(AfterSale::getCompleteTime, now));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "售后状态已变化，退款完成失败");
        }

        OrderSub sub = orderSubMapper.selectById(afterSale.getSubOrderId());
        if (sub == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "子订单不存在");
        }
        String subStatusBeforeRefund = sub.getStatus();
        BigDecimal refundAmount = afterSale.getRefundAmount() == null ? BigDecimal.ZERO : afterSale.getRefundAmount();
        BigDecimal alreadyRefunded = BigDecimal.ZERO;
        List<AfterSale> completedBefore = afterSaleMapper.selectList(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getSubOrderId, sub.getId())
                .eq(AfterSale::getStatus, AfterSaleStatus.COMPLETED)
                .ne(AfterSale::getId, afterSale.getId()));
        for (AfterSale completed : completedBefore) {
            alreadyRefunded = alreadyRefunded.add(completed.getRefundAmount() == null
                    ? BigDecimal.ZERO : completed.getRefundAmount());
        }
        BigDecimal totalRefunded = alreadyRefunded.add(refundAmount);
        boolean fullRefund = totalRefunded.compareTo(sub.getPayAmount()) >= 0;
        String subStatus = fullRefund ? "REFUNDED" : "PARTIAL_REFUNDED";
        orderSubMapper.update(null, new LambdaUpdateWrapper<OrderSub>()
                .eq(OrderSub::getId, sub.getId())
                .in(OrderSub::getStatus, "TO_SHIP", "SHIPPED", "COMPLETED", "PARTIAL_REFUNDED")
                .set(OrderSub::getStatus, subStatus));

        List<AfterSaleItem> items = afterSaleItemMapper.selectList(new LambdaQueryWrapper<AfterSaleItem>()
                .eq(AfterSaleItem::getAfterSaleId, afterSale.getId()));
        boolean restoreStock = AfterSaleStatus.TYPE_RETURN_REFUND.equals(afterSale.getType())
                // 仅退款但订单尚未发货（平台强制关闭）：商品未出库，需回补库存
                || (AfterSaleStatus.TYPE_REFUND_ONLY.equals(afterSale.getType())
                && "TO_SHIP".equals(subStatusBeforeRefund));
        if (restoreStock) {
            for (AfterSaleItem item : items) {
                int restored = productSkuMapper.restoreStock(item.getSkuId(), item.getQuantity());
                if (restored == 0) {
                    throw new BizException(ErrorCode.CONFLICT, "库存回补失败");
                }
            }
        }
        if (fullRefund) {
            List<StockReservation> reservations = stockReservationMapper.selectList(
                    new LambdaQueryWrapper<StockReservation>()
                            .eq(StockReservation::getSubOrderId, sub.getId())
                            .eq(StockReservation::getStatus, "DEDUCTED"));
            for (StockReservation reservation : reservations) {
                reservation.setStatus("RELEASED");
                stockReservationMapper.updateById(reservation);
            }
        }

        adjustCommission(sub, refundAmount, alreadyRefunded, fullRefund);

        Long remaining = orderSubMapper.selectCount(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMainOrderId, afterSale.getMainOrderId())
                .notIn(OrderSub::getStatus, "REFUNDED", "CANCELLED"));
        if (remaining == null || remaining == 0) {
            orderMainMapper.update(null, new LambdaUpdateWrapper<OrderMain>()
                    .eq(OrderMain::getId, afterSale.getMainOrderId())
                    .in(OrderMain::getStatus, "PAID", "COMPLETED")
                    .set(OrderMain::getStatus, "REFUNDED")
                    .set(OrderMain::getCloseTime, now));
        }

        afterSaleLogService.log(afterSale.getId(), "SYSTEM", null, "REFUND_SUCCESS",
                AfterSaleStatus.REFUNDING, AfterSaleStatus.COMPLETED,
                "退款成功，退款单号 " + record.getRefundNo());
    }

    private void adjustCommission(OrderSub sub, BigDecimal refundAmount,
                                  BigDecimal alreadyRefunded, boolean fullRefund) {
        CommissionRecord commission = commissionRecordMapper.selectOne(new LambdaQueryWrapper<CommissionRecord>()
                .eq(CommissionRecord::getOrderSubId, sub.getId())
                .last("FOR UPDATE"));
        if (commission == null) {
            return;
        }
        String oldStatus = commission.getStatus();
        if (!"PENDING".equals(oldStatus) && !"SETTLING".equals(oldStatus) && !"SETTLED".equals(oldStatus)) {
            return;
        }
        boolean unsettled = !"SETTLED".equals(oldStatus);
        if (fullRefund) {
            String status = unsettled ? "CANCELLED" : "REVERSED";
            commissionRecordMapper.update(null, new LambdaUpdateWrapper<CommissionRecord>()
                    .eq(CommissionRecord::getId, commission.getId())
                    .set(CommissionRecord::getStatus, status)
                    .set(CommissionRecord::getCommissionAmount, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)));
            if ("REVERSED".equals(status)) {
                adjustSettledRefund(commission);
            }
            return;
        }

        BigDecimal remainingOrderAmount = sub.getPayAmount().subtract(alreadyRefunded)
                .max(new BigDecimal("0.01"));
        BigDecimal ratio = refundAmount.divide(remainingOrderAmount, 6, RoundingMode.HALF_UP)
                .min(BigDecimal.ONE);
        BigDecimal reduction = commission.getCommissionAmount().multiply(ratio).setScale(2, RoundingMode.HALF_UP);
        BigDecimal remaining = commission.getCommissionAmount().subtract(reduction)
                .max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        LambdaUpdateWrapper<CommissionRecord> wrapper = new LambdaUpdateWrapper<CommissionRecord>()
                .eq(CommissionRecord::getId, commission.getId());
        boolean becomesReversed = remaining.compareTo(BigDecimal.ZERO) == 0 && !unsettled;
        if (remaining.compareTo(BigDecimal.ZERO) == 0) {
            wrapper.set(CommissionRecord::getStatus, unsettled ? "CANCELLED" : "REVERSED");
        }
        wrapper.set(CommissionRecord::getCommissionAmount, remaining);
        commissionRecordMapper.update(null, wrapper);
        if (becomesReversed) {
            adjustSettledRefund(commission);
        }
    }

    /**
     * 已结算（已入账商家余额）的佣金被退款冲销：从可提现余额扣回当时结算给商家的金额。
     */
    private void adjustSettledRefund(CommissionRecord commission) {
        BigDecimal orderAmount = commission.getOrderAmount() == null ? BigDecimal.ZERO : commission.getOrderAmount();
        BigDecimal paidCommission = commission.getCommissionAmount() == null
                ? BigDecimal.ZERO : commission.getCommissionAmount();
        BigDecimal settledAmount = orderAmount.subtract(paidCommission).max(BigDecimal.ZERO);
        if (settledAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        fundAccountService.debitForRefund(commission.getMerchantId(), settledAmount,
                "AS-REFUND-" + commission.getId(), "售后退款冲减已结算佣金（子订单 #" + commission.getOrderSubId() + "）");
    }

    private String truncate(String message) {
        if (message == null) {
            return "退款失败";
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }
}
