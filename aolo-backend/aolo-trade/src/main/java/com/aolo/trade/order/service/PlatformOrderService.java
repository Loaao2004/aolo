package com.aolo.trade.order.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.aftersale.constant.AfterSaleStatus;
import com.aolo.trade.aftersale.entity.AfterSale;
import com.aolo.trade.aftersale.mapper.AfterSaleMapper;
import com.aolo.trade.aftersale.service.AfterSaleService;
import com.aolo.trade.aftersale.service.RefundService;
import com.aolo.trade.commission.entity.CommissionRecord;
import com.aolo.trade.commission.mapper.CommissionRecordMapper;
import com.aolo.trade.order.entity.OrderItem;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.mapper.OrderItemMapper;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.aolo.trade.order.vo.OrderMainVO;
import com.aolo.trade.order.vo.PlatformOrderVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;

/**
 * 平台订单监管服务。
 */
@Service
public class PlatformOrderService {

    private final OrderMainMapper orderMainMapper;
    private final OrderSubMapper orderSubMapper;
    private final OrderItemMapper orderItemMapper;
    private final CommissionRecordMapper commissionRecordMapper;
    private final AfterSaleMapper afterSaleMapper;
    private final AfterSaleService afterSaleService;
    private final RefundService refundService;
    private final OrderService orderService;

    public PlatformOrderService(OrderMainMapper orderMainMapper,
                                OrderSubMapper orderSubMapper,
                                OrderItemMapper orderItemMapper,
                                CommissionRecordMapper commissionRecordMapper,
                                AfterSaleMapper afterSaleMapper,
                                AfterSaleService afterSaleService,
                                RefundService refundService,
                                OrderService orderService) {
        this.orderMainMapper = orderMainMapper;
        this.orderSubMapper = orderSubMapper;
        this.orderItemMapper = orderItemMapper;
        this.commissionRecordMapper = commissionRecordMapper;
        this.afterSaleMapper = afterSaleMapper;
        this.afterSaleService = afterSaleService;
        this.refundService = refundService;
        this.orderService = orderService;
    }

    public PageResult<PlatformOrderVO> page(String status,
                                            String orderNo,
                                            Long storeId,
                                            PageQuery pageQuery) {
        LambdaQueryWrapper<OrderMain> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(OrderMain::getStatus, status);
        }
        if (StringUtils.hasText(orderNo)) {
            wrapper.like(OrderMain::getOrderNo, orderNo);
        }
        if (storeId != null) {
            List<Long> mainOrderIds = orderSubMapper.selectList(new LambdaQueryWrapper<OrderSub>()
                            .select(OrderSub::getMainOrderId)
                            .eq(OrderSub::getStoreId, storeId))
                    .stream()
                    .map(OrderSub::getMainOrderId)
                    .distinct()
                    .toList();
            if (mainOrderIds.isEmpty()) {
                return PageResult.of(pageQuery.getPageNum(), pageQuery.getPageSize(), 0, List.of());
            }
            wrapper.in(OrderMain::getId, mainOrderIds);
        }
        wrapper.orderByDesc(OrderMain::getCreateTime);

        Page<OrderMain> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        Page<OrderMain> result = orderMainMapper.selectPage(page, wrapper);
        List<PlatformOrderVO> list = result.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    public OrderMainVO detail(String orderNo) {
        return orderService.detailByOrderNo(orderNo);
    }

    /**
     * 平台强制关闭已支付未发货的子订单：创建售后单并走渠道退款；退款失败保留现场，可重复调用重试。
     */
    public void closeSubOrder(String orderNo, String subOrderNo, String reason) {
        OrderMain main = orderMainMapper.selectOne(new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getOrderNo, orderNo));
        if (main == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "订单不存在");
        }
        if (!"PAID".equals(main.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "主订单状态不允许强制关闭");
        }
        OrderSub sub = orderSubMapper.selectOne(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getSubOrderNo, subOrderNo)
                .eq(OrderSub::getMainOrderId, main.getId()));
        if (sub == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "子订单不存在");
        }
        if (!"TO_SHIP".equals(sub.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "只有已支付未发货的子订单可以强制关闭");
        }

        // 佣金已结算则不允许强关，避免退款后冲销已结算佣金
        CommissionRecord record = commissionRecordMapper.selectOne(new LambdaQueryWrapper<CommissionRecord>()
                .eq(CommissionRecord::getOrderSubId, sub.getId())
                .last("FOR UPDATE"));
        if (record != null && ("SETTLED".equals(record.getStatus()) || "SETTLING".equals(record.getStatus()))) {
            throw new BizException(ErrorCode.CONFLICT, "佣金已结算或结算中，不能强制关闭");
        }

        String closeReason = StringUtils.hasText(reason) ? reason : "平台强制关闭";
        AfterSale retryable = afterSaleMapper.selectOne(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getSubOrderId, sub.getId())
                .eq(AfterSale::getType, AfterSaleStatus.TYPE_REFUND_ONLY)
                .eq(AfterSale::getReason, AfterSaleStatus.REASON_PLATFORM_FORCE_CLOSE)
                .in(AfterSale::getStatus, AfterSaleStatus.REFUND_FAILED, AfterSaleStatus.REFUNDING)
                .orderByDesc(AfterSale::getId)
                .last("LIMIT 1"));

        Long afterSaleId;
        if (retryable != null) {
            // 上次退款失败，复用原售后单重试
            afterSaleId = retryable.getId();
        } else {
            Long active = afterSaleMapper.selectCount(new LambdaQueryWrapper<AfterSale>()
                    .eq(AfterSale::getSubOrderId, sub.getId())
                    .in(AfterSale::getStatus, AfterSaleStatus.ACTIVE_STATUSES));
            if (active != null && active > 0) {
                throw new BizException(ErrorCode.CONFLICT, "该子订单存在进行中的售后，不能强制关闭");
            }
            BigDecimal refundAmount = sub.getPayAmount();
            if (refundAmount == null || refundAmount.signum() <= 0) {
                throw new BizException(ErrorCode.CONFLICT, "订单退款金额异常");
            }
            List<OrderItem> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                    .eq(OrderItem::getOrderSubId, sub.getId()));
            if (items.isEmpty()) {
                throw new BizException(ErrorCode.CONFLICT, "子订单商品不存在");
            }
            afterSaleId = afterSaleService.createPlatformForceClose(main, sub, items, refundAmount, closeReason);
        }

        if (!refundService.refund(afterSaleId)) {
            throw new BizException(ErrorCode.CONFLICT, "退款失败，可重试");
        }
    }

    private PlatformOrderVO toVO(OrderMain order) {
        PlatformOrderVO vo = new PlatformOrderVO();
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setMemberId(order.getMemberId());
        vo.setTotalAmount(order.getTotalAmount());
        vo.setShippingFee(order.getShippingFee());
        vo.setPayAmount(order.getPayAmount());
        vo.setStatus(order.getStatus());
        vo.setPayTime(order.getPayTime());
        vo.setCloseTime(order.getCloseTime());
        vo.setReceiverName(order.getReceiverName());
        vo.setReceiverPhone(order.getReceiverPhone());
        vo.setReceiverAddress(joinAddress(order));
        vo.setRemark(order.getRemark());
        vo.setCreateTime(order.getCreateTime());
        return vo;
    }

    private String joinAddress(OrderMain order) {
        StringBuilder sb = new StringBuilder();
        append(sb, order.getReceiverProvince());
        append(sb, order.getReceiverCity());
        append(sb, order.getReceiverDistrict());
        append(sb, order.getReceiverDetail());
        return sb.toString();
    }

    private void append(StringBuilder sb, String value) {
        if (StringUtils.hasText(value)) {
            sb.append(value);
        }
    }
}
