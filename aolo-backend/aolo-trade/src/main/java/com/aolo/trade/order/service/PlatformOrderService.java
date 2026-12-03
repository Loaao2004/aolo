package com.aolo.trade.order.service;

import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.aolo.trade.order.vo.OrderMainVO;
import com.aolo.trade.order.vo.PlatformOrderVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 平台订单监管服务（只读）。
 */
@Service
public class PlatformOrderService {

    private final OrderMainMapper orderMainMapper;
    private final OrderSubMapper orderSubMapper;
    private final OrderService orderService;

    public PlatformOrderService(OrderMainMapper orderMainMapper,
                                OrderSubMapper orderSubMapper,
                                OrderService orderService) {
        this.orderMainMapper = orderMainMapper;
        this.orderSubMapper = orderSubMapper;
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
