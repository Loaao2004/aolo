package com.aolo.trade.order.task;

import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.service.OrderService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 超时未支付订单自动取消。
 */
@Slf4j
@Component
public class OrderTimeoutTask {

    private final OrderMainMapper orderMainMapper;
    private final OrderService orderService;

    public OrderTimeoutTask(OrderMainMapper orderMainMapper, OrderService orderService) {
        this.orderMainMapper = orderMainMapper;
        this.orderService = orderService;
    }

    @Scheduled(fixedDelay = 60000)
    public void cancelExpiredOrders() {
        List<OrderMain> orders = orderMainMapper.selectList(new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getStatus, "UNPAID")
                .le(OrderMain::getCreateTime, LocalDateTime.now().minusMinutes(30))
                .orderByAsc(OrderMain::getCreateTime)
                .last("LIMIT 100"));

        for (OrderMain order : orders) {
            try {
                orderService.cancelTimeout(order);
            } catch (Exception e) {
                log.error("取消超时订单失败, orderNo={}", order.getOrderNo(), e);
            }
        }
    }
}
