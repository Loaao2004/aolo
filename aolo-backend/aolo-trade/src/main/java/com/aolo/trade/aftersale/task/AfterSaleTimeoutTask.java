package com.aolo.trade.aftersale.task;

import com.aolo.trade.aftersale.constant.AfterSaleStatus;
import com.aolo.trade.aftersale.entity.AfterSale;
import com.aolo.trade.aftersale.mapper.AfterSaleMapper;
import com.aolo.trade.aftersale.service.AfterSaleService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
 * 商家超时未处理的售后自动同意。
 */
@Slf4j
@Component
public class AfterSaleTimeoutTask {

    private static final String LOCK_KEY = "aolo:task:after-sale-timeout";
    private static final Duration LOCK_TTL = Duration.ofSeconds(55);
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final AfterSaleMapper afterSaleMapper;
    private final AfterSaleService afterSaleService;
    private final StringRedisTemplate redisTemplate;

    @Value("${app.after-sale.auto-approve-days:7}")
    private int autoApproveDays;

    public AfterSaleTimeoutTask(AfterSaleMapper afterSaleMapper,
                                AfterSaleService afterSaleService,
                                StringRedisTemplate redisTemplate) {
        this.afterSaleMapper = afterSaleMapper;
        this.afterSaleService = afterSaleService;
        this.redisTemplate = redisTemplate;
    }

    @Scheduled(fixedDelay = 60000)
    public void autoApproveTimeout() {
        String lockToken = UUID.randomUUID().toString();
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(LOCK_KEY, lockToken, LOCK_TTL);
        if (!Boolean.TRUE.equals(locked)) {
            log.debug("售后超时任务已被其他实例执行，跳过本轮");
            return;
        }
        try {
            int days = autoApproveDays > 0 ? autoApproveDays : 7;
            LocalDateTime deadline = LocalDateTime.now().minusDays(days);
            List<AfterSale> pending = afterSaleMapper.selectList(new LambdaQueryWrapper<AfterSale>()
                    .eq(AfterSale::getStatus, AfterSaleStatus.PENDING_MERCHANT)
                    .le(AfterSale::getCreateTime, deadline)
                    .orderByAsc(AfterSale::getCreateTime)
                    .last("LIMIT 50"));
            int processed = 0;
            for (AfterSale afterSale : pending) {
                try {
                    if (afterSaleService.autoApproveTimeout(afterSale.getId())) {
                        processed++;
                    }
                } catch (Exception e) {
                    log.error("售后超时自动同意失败, afterSaleNo={}", afterSale.getAfterSaleNo(), e);
                }
            }
            if (processed > 0) {
                log.info("售后超时自动同意完成，处理 {} 条", processed);
            }
        } finally {
            redisTemplate.execute(UNLOCK_SCRIPT, List.of(LOCK_KEY), lockToken);
        }
    }
}
