package com.aolo.trade.order.task;

import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.service.OrderService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 超时未支付订单自动取消。
 */
@Slf4j
@Component
public class OrderTimeoutTask {

    private static final String LOCK_KEY = "aolo:task:order-timeout";
    private static final Duration LOCK_TTL = Duration.ofSeconds(55);
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final OrderMainMapper orderMainMapper;
    private final OrderService orderService;
    private final StringRedisTemplate redisTemplate;

    public OrderTimeoutTask(OrderMainMapper orderMainMapper, OrderService orderService,
                            StringRedisTemplate redisTemplate) {
        this.orderMainMapper = orderMainMapper;
        this.orderService = orderService;
        this.redisTemplate = redisTemplate;
    }

    @Scheduled(fixedDelay = 60000)
    public void cancelExpiredOrders() {
        String lockToken = UUID.randomUUID().toString();
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(LOCK_KEY, lockToken, LOCK_TTL);
        if (!Boolean.TRUE.equals(locked)) {
            log.debug("超时订单任务已被其他实例执行，跳过本轮");
            return;
        }
        try {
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
        } finally {
            redisTemplate.execute(UNLOCK_SCRIPT, List.of(LOCK_KEY), lockToken);
        }
    }
}
