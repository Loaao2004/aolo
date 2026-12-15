package com.aolo.trade.order.task;

import com.aolo.trade.aftersale.constant.AfterSaleStatus;
import com.aolo.trade.aftersale.entity.AfterSale;
import com.aolo.trade.aftersale.mapper.AfterSaleMapper;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 发货后 T+N 天自动确认收货（买家未手动确认且无进行中售后）。
 */
@Slf4j
@Component
public class AutoConfirmReceiptTask {

    private static final String LOCK_KEY = "aolo:task:auto-confirm-receipt";
    private static final Duration LOCK_TTL = Duration.ofSeconds(55);
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final OrderSubMapper orderSubMapper;
    private final OrderMainMapper orderMainMapper;
    private final AfterSaleMapper afterSaleMapper;
    private final StringRedisTemplate redisTemplate;

    @Value("${app.order.auto-confirm-days:7}")
    private int autoConfirmDays;

    public AutoConfirmReceiptTask(OrderSubMapper orderSubMapper,
                                  OrderMainMapper orderMainMapper,
                                  AfterSaleMapper afterSaleMapper,
                                  StringRedisTemplate redisTemplate) {
        this.orderSubMapper = orderSubMapper;
        this.orderMainMapper = orderMainMapper;
        this.afterSaleMapper = afterSaleMapper;
        this.redisTemplate = redisTemplate;
    }

    @Scheduled(fixedDelay = 60000)
    public void autoConfirm() {
        String lockToken = UUID.randomUUID().toString();
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(LOCK_KEY, lockToken, LOCK_TTL);
        if (!Boolean.TRUE.equals(locked)) {
            log.debug("自动确认收货任务已被其他实例执行，跳过本轮");
            return;
        }
        try {
            int days = autoConfirmDays > 0 ? autoConfirmDays : 7;
            LocalDateTime deadline = LocalDateTime.now().minusDays(days);
            List<OrderSub> subs = orderSubMapper.selectList(new LambdaQueryWrapper<OrderSub>()
                    .eq(OrderSub::getStatus, "SHIPPED")
                    .le(OrderSub::getShipTime, deadline)
                    .orderByAsc(OrderSub::getShipTime)
                    .last("LIMIT 100"));
            int processed = 0;
            for (OrderSub sub : subs) {
                try {
                    if (confirmOne(sub)) {
                        processed++;
                    }
                } catch (Exception e) {
                    log.error("自动确认收货失败, subOrderNo={}", sub.getSubOrderNo(), e);
                }
            }
            if (processed > 0) {
                log.info("自动确认收货完成，处理 {} 条", processed);
            }
        } finally {
            redisTemplate.execute(UNLOCK_SCRIPT, List.of(LOCK_KEY), lockToken);
        }
    }

    private boolean confirmOne(OrderSub sub) {
        Long activeAfterSale = afterSaleMapper.selectCount(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getSubOrderId, sub.getId())
                .in(AfterSale::getStatus, AfterSaleStatus.ACTIVE_STATUSES));
        if (activeAfterSale != null && activeAfterSale > 0) {
            return false;
        }
        int updated = orderSubMapper.update(null, new LambdaUpdateWrapper<OrderSub>()
                .eq(OrderSub::getId, sub.getId())
                .eq(OrderSub::getStatus, "SHIPPED")
                .set(OrderSub::getStatus, "COMPLETED")
                .set(OrderSub::getReceiveTime, LocalDateTime.now()));
        if (updated == 0) {
            return false;
        }
        Long unfinished = orderSubMapper.selectCount(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMainOrderId, sub.getMainOrderId())
                .notIn(OrderSub::getStatus, "COMPLETED", "CANCELLED"));
        if (unfinished == null || unfinished == 0) {
            orderMainMapper.update(null, new LambdaUpdateWrapper<OrderMain>()
                    .eq(OrderMain::getId, sub.getMainOrderId())
                    .eq(OrderMain::getStatus, "PAID")
                    .set(OrderMain::getStatus, "COMPLETED"));
        }
        return true;
    }
}
