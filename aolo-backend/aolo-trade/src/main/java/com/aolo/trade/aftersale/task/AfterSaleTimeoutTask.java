package com.aolo.trade.aftersale.task;

import com.aolo.trade.aftersale.constant.AfterSaleStatus;
import com.aolo.trade.aftersale.entity.AfterSale;
import com.aolo.trade.aftersale.mapper.AfterSaleMapper;
import com.aolo.trade.aftersale.service.AfterSaleService;
import com.aolo.trade.aftersale.service.AfterSaleSlaConfigService;
import com.aolo.trade.notification.service.NotificationService;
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
    private final AfterSaleSlaConfigService afterSaleSlaConfigService;
    private final NotificationService notificationService;
    private final StringRedisTemplate redisTemplate;

    @Value("${app.after-sale.auto-approve-days:7}")
    private int autoApproveDays;

    public AfterSaleTimeoutTask(AfterSaleMapper afterSaleMapper,
                                AfterSaleService afterSaleService,
                                AfterSaleSlaConfigService afterSaleSlaConfigService,
                                NotificationService notificationService,
                                StringRedisTemplate redisTemplate) {
        this.afterSaleMapper = afterSaleMapper;
        this.afterSaleService = afterSaleService;
        this.afterSaleSlaConfigService = afterSaleSlaConfigService;
        this.notificationService = notificationService;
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
            scanSla();
        } finally {
            redisTemplate.execute(UNLOCK_SCRIPT, List.of(LOCK_KEY), lockToken);
        }
    }

    /**
     * SLA 催办：待商家处理/待平台裁决超过预警阈值提醒（WARN），超过超时阈值再次提醒（OVERDUE）；dedupe 幂等。
     * 阈值取 after_sale_sla_config（默认 24h / 48h），与列表 applySla 同源。
     */
    private void scanSla() {
        AfterSaleSlaConfigService.Thresholds sla = afterSaleSlaConfigService.thresholds();
        int warnHours = sla.warnHours();
        int overdueHours = sla.overdueHours();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime warnLine = now.minusHours(warnHours);
        LocalDateTime overdueLine = now.minusHours(overdueHours);
        List<AfterSale> pendingMerchant = afterSaleMapper.selectList(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getStatus, AfterSaleStatus.PENDING_MERCHANT)
                .le(AfterSale::getUpdateTime, warnLine)
                .orderByAsc(AfterSale::getUpdateTime)
                .last("LIMIT 200"));
        for (AfterSale afterSale : pendingMerchant) {
            boolean overdue = afterSale.getUpdateTime() != null && !afterSale.getUpdateTime().isAfter(overdueLine);
            String level = overdue ? "OVERDUE" : "WARN";
            int hours = overdue ? overdueHours : warnHours;
            notificationService.notifyMerchant(afterSale.getMerchantId(), "AFTER_SALE_SLA",
                    overdue ? "售后处理已超 " + overdueHours + " 小时" : "售后待处理提醒",
                    "售后单 " + afterSale.getAfterSaleNo() + " 已等待超过 " + hours + " 小时未处理，请尽快处理。",
                    "AFTER_SALE", afterSale.getAfterSaleNo(),
                    "sla:" + afterSale.getAfterSaleNo() + ":PENDING_MERCHANT:" + level);
        }
        List<AfterSale> pendingPlatform = afterSaleMapper.selectList(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getStatus, AfterSaleStatus.PLATFORM_PENDING)
                .le(AfterSale::getUpdateTime, warnLine)
                .orderByAsc(AfterSale::getUpdateTime)
                .last("LIMIT 200"));
        for (AfterSale afterSale : pendingPlatform) {
            boolean overdue = afterSale.getUpdateTime() != null && !afterSale.getUpdateTime().isAfter(overdueLine);
            String level = overdue ? "OVERDUE" : "WARN";
            int hours = overdue ? overdueHours : warnHours;
            notificationService.notifyPlatform("AFTER_SALE_SLA",
                    overdue ? "售后裁决已超 " + overdueHours + " 小时" : "售后待裁决提醒",
                    "售后单 " + afterSale.getAfterSaleNo() + " 已等待平台裁决超过 " + hours + " 小时，请尽快处理。",
                    "AFTER_SALE", afterSale.getAfterSaleNo(),
                    "sla:" + afterSale.getAfterSaleNo() + ":PLATFORM_PENDING:" + level);
        }
    }
}
