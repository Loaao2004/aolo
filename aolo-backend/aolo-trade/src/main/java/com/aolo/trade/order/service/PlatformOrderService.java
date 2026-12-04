package com.aolo.trade.order.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.product.spu.mapper.ProductSkuMapper;
import com.aolo.trade.commission.entity.CommissionRecord;
import com.aolo.trade.commission.mapper.CommissionRecordMapper;
import com.aolo.trade.order.entity.OrderItem;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.entity.StockReservation;
import com.aolo.trade.order.mapper.OrderItemMapper;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.aolo.trade.order.mapper.StockReservationMapper;
import com.aolo.trade.order.vo.OrderMainVO;
import com.aolo.trade.order.vo.PlatformOrderVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 平台订单监管服务（只读）。
 */
@Service
public class PlatformOrderService {

    private final OrderMainMapper orderMainMapper;
    private final OrderSubMapper orderSubMapper;
    private final OrderItemMapper orderItemMapper;
    private final ProductSkuMapper productSkuMapper;
    private final StockReservationMapper stockReservationMapper;
    private final CommissionRecordMapper commissionRecordMapper;
    private final OrderService orderService;

    public PlatformOrderService(OrderMainMapper orderMainMapper,
                                OrderSubMapper orderSubMapper,
                                OrderItemMapper orderItemMapper,
                                ProductSkuMapper productSkuMapper,
                                StockReservationMapper stockReservationMapper,
                                CommissionRecordMapper commissionRecordMapper,
                                OrderService orderService) {
        this.orderMainMapper = orderMainMapper;
        this.orderSubMapper = orderSubMapper;
        this.orderItemMapper = orderItemMapper;
        this.productSkuMapper = productSkuMapper;
        this.stockReservationMapper = stockReservationMapper;
        this.commissionRecordMapper = commissionRecordMapper;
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
     * 平台强制关闭已支付未发货的子订单：关单、回补库存、作废未结算佣金。
     */
    @Transactional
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

        // 锁住佣金记录，避免与平台结算并发时把已结算记录删除
        CommissionRecord record = commissionRecordMapper.selectOne(new LambdaQueryWrapper<CommissionRecord>()
                .eq(CommissionRecord::getOrderSubId, sub.getId())
                .last("FOR UPDATE"));
        if (record != null && "SETTLED".equals(record.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "佣金已结算，不能强制关闭");
        }

        String closeReason = StringUtils.hasText(reason) ? reason : "平台强制关闭";
        int updated = orderSubMapper.update(null, new LambdaUpdateWrapper<OrderSub>()
                .eq(OrderSub::getId, sub.getId())
                .eq(OrderSub::getStatus, "TO_SHIP")
                .set(OrderSub::getStatus, "CANCELLED")
                .set(OrderSub::getCancelReason, closeReason));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "订单状态已变化，关闭失败");
        }

        List<OrderItem> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderSubId, sub.getId()));
        for (OrderItem item : items) {
            int restored = productSkuMapper.restoreStock(item.getSkuId(), item.getQuantity());
            if (restored == 0) {
                throw new BizException(ErrorCode.CONFLICT, "库存回补失败");
            }
        }

        // 已支付订单的预占记录同步标记为已释放，避免审计时仍显示已扣减
        List<StockReservation> reservations = stockReservationMapper.selectList(
                new LambdaQueryWrapper<StockReservation>()
                        .eq(StockReservation::getSubOrderId, sub.getId())
                        .eq(StockReservation::getStatus, "DEDUCTED"));
        for (StockReservation reservation : reservations) {
            reservation.setStatus("RELEASED");
            stockReservationMapper.updateById(reservation);
        }

        if (record != null) {
            int deleted = commissionRecordMapper.delete(new LambdaQueryWrapper<CommissionRecord>()
                    .eq(CommissionRecord::getId, record.getId())
                    .eq(CommissionRecord::getStatus, "PENDING"));
            if (deleted == 0) {
                throw new BizException(ErrorCode.CONFLICT, "佣金状态已变化，关闭失败");
            }
        }

        Long notCancelled = orderSubMapper.selectCount(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMainOrderId, main.getId())
                .ne(OrderSub::getStatus, "CANCELLED"));
        if (notCancelled == null || notCancelled == 0) {
            orderMainMapper.update(null, new LambdaUpdateWrapper<OrderMain>()
                    .eq(OrderMain::getId, main.getId())
                    .eq(OrderMain::getStatus, "PAID")
                    .set(OrderMain::getStatus, "CLOSED")
                    .set(OrderMain::getCloseTime, LocalDateTime.now())
                    .set(OrderMain::getCancelReason, closeReason));
            return;
        }

        Long unfinished = orderSubMapper.selectCount(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMainOrderId, main.getId())
                .notIn(OrderSub::getStatus, "COMPLETED", "CANCELLED"));
        if (unfinished == null || unfinished == 0) {
            Long completed = orderSubMapper.selectCount(new LambdaQueryWrapper<OrderSub>()
                    .eq(OrderSub::getMainOrderId, main.getId())
                    .eq(OrderSub::getStatus, "COMPLETED"));
            if (completed != null && completed > 0) {
                orderMainMapper.update(null, new LambdaUpdateWrapper<OrderMain>()
                        .eq(OrderMain::getId, main.getId())
                        .eq(OrderMain::getStatus, "PAID")
                        .set(OrderMain::getStatus, "COMPLETED"));
            }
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
