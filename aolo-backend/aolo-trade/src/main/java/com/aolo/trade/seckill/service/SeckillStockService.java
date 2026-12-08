package com.aolo.trade.seckill.service;

import com.aolo.trade.seckill.entity.SeckillActivity;
import com.aolo.trade.seckill.entity.SeckillItem;
import com.aolo.trade.seckill.entity.SeckillRecord;
import com.aolo.trade.seckill.mapper.SeckillItemMapper;
import com.aolo.trade.seckill.mapper.SeckillRecordMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 秒杀库存缓存：Redis 原子扣减 + 订单取消回补。
 */
@Slf4j
@Service
public class SeckillStockService {

    private static final String STOCK_KEY_PREFIX = "aolo:seckill:stock:";
    private static final String USER_KEY_PREFIX = "aolo:seckill:user:";

    /**
     * 返回 -1：库存key不存在；-2：超过限购；-3：库存不足；1：扣减成功。
     */
    private static final DefaultRedisScript<Long> DEDUCT_SCRIPT = new DefaultRedisScript<>(
            "local stock = redis.call('GET', KEYS[1]) "
                    + "if not stock then return -1 end "
                    + "local bought = tonumber(redis.call('GET', KEYS[2]) or '0') "
                    + "local qty = tonumber(ARGV[1]) "
                    + "local limit = tonumber(ARGV[2]) "
                    + "if bought + qty > limit then return -2 end "
                    + "if tonumber(stock) < qty then return -3 end "
                    + "redis.call('DECRBY', KEYS[1], qty) "
                    + "redis.call('INCRBY', KEYS[2], qty) "
                    + "return 1",
            Long.class);

    /**
     * 回补库存；仅当库存key存在时回补，避免生成无 TTL 的脏key。
     */
    private static final DefaultRedisScript<Long> RESTORE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('EXISTS', KEYS[1]) == 1 then redis.call('INCRBY', KEYS[1], ARGV[1]) end "
                    + "local bought = tonumber(redis.call('GET', KEYS[2]) or '0') "
                    + "local qty = tonumber(ARGV[1]) "
                    + "if bought >= qty then redis.call('DECRBY', KEYS[2], qty) end "
                    + "return 1",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final SeckillItemMapper seckillItemMapper;
    private final SeckillRecordMapper seckillRecordMapper;

    public SeckillStockService(StringRedisTemplate redisTemplate,
                               SeckillItemMapper seckillItemMapper,
                               SeckillRecordMapper seckillRecordMapper) {
        this.redisTemplate = redisTemplate;
        this.seckillItemMapper = seckillItemMapper;
        this.seckillRecordMapper = seckillRecordMapper;
    }

    public enum DeductResult {
        OK,
        STOCK_EMPTY,
        LIMIT_EXCEEDED,
        UNAVAILABLE
    }

    /**
     * 尝试扣减秒杀库存和买家购买额度；Redis 异常时返回 UNAVAILABLE 由数据库兜底。
     */
    public DeductResult tryDeduct(SeckillItem item, SeckillActivity activity, Long memberId, int quantity) {
        String stockKey = stockKey(item.getId());
        String userKey = userKey(item.getId(), memberId);
        try {
            for (int attempt = 0; attempt < 2; attempt++) {
                ensureStockKey(item, activity, stockKey);
                Long result = redisTemplate.execute(DEDUCT_SCRIPT, List.of(stockKey, userKey),
                        String.valueOf(quantity), String.valueOf(item.getPerMemberLimit()));
                if (result == null) {
                    return DeductResult.UNAVAILABLE;
                }
                if (result == -1) {
                    continue;
                }
                if (result == -2) {
                    return DeductResult.LIMIT_EXCEEDED;
                }
                if (result == -3) {
                    return DeductResult.STOCK_EMPTY;
                }
                return DeductResult.OK;
            }
            return DeductResult.STOCK_EMPTY;
        } catch (Exception e) {
            log.warn("秒杀库存 Redis 扣减失败，降级为数据库校验, itemId={}", item.getId(), e);
            return DeductResult.UNAVAILABLE;
        }
    }

    /**
     * 下单失败或订单取消时回补 Redis 库存与限购额度。
     */
    public void restore(Long itemId, Long memberId, int quantity) {
        try {
            redisTemplate.execute(RESTORE_SCRIPT, List.of(stockKey(itemId), userKey(itemId, memberId)),
                    String.valueOf(quantity));
        } catch (Exception e) {
            log.warn("秒杀库存 Redis 回补失败, itemId={}, memberId={}, quantity={}",
                    itemId, memberId, quantity, e);
        }
    }

    /**
     * 平台修改库存/状态后清除库存缓存，下次下单按数据库重新初始化。
     */
    public void resetStock(Long itemId) {
        try {
            redisTemplate.delete(stockKey(itemId));
        } catch (Exception e) {
            log.warn("秒杀库存缓存清理失败, itemId={}", itemId, e);
        }
    }

    public void resetStocks(Collection<Long> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return;
        }
        try {
            redisTemplate.delete(itemIds.stream().map(this::stockKey).toList());
        } catch (Exception e) {
            log.warn("秒杀库存缓存批量清理失败", e);
        }
    }

    /**
     * 订单取消：秒杀记录置为 CANCELLED，并回补已售数量和 Redis 库存。
     */
    public void releaseOrder(String orderNo) {
        SeckillRecord record = seckillRecordMapper.selectOne(new LambdaQueryWrapper<SeckillRecord>()
                .eq(SeckillRecord::getOrderNo, orderNo)
                .last("LIMIT 1"));
        if (record == null || !"VALID".equals(record.getStatus())) {
            return;
        }
        int updated = seckillRecordMapper.update(null, new LambdaUpdateWrapper<SeckillRecord>()
                .eq(SeckillRecord::getId, record.getId())
                .eq(SeckillRecord::getStatus, "VALID")
                .set(SeckillRecord::getStatus, "CANCELLED"));
        if (updated == 0) {
            return;
        }
        seckillItemMapper.decreaseSold(record.getItemId(), record.getQuantity());
        restore(record.getItemId(), record.getMemberId(), record.getQuantity());
    }

    private void ensureStockKey(SeckillItem item, SeckillActivity activity, String stockKey) {
        if (Boolean.TRUE.equals(redisTemplate.hasKey(stockKey))) {
            return;
        }
        int stock = item.getSeckillStock() == null ? 0 : item.getSeckillStock();
        int sold = item.getSoldCount() == null ? 0 : item.getSoldCount();
        int remaining = Math.max(0, stock - sold);
        redisTemplate.opsForValue().setIfAbsent(stockKey, String.valueOf(remaining), cacheTtl(activity));
    }

    private Duration cacheTtl(SeckillActivity activity) {
        LocalDateTime expireAt = activity.getEndTime() == null
                ? LocalDateTime.now().plusDays(1)
                : activity.getEndTime().plusDays(1);
        Duration duration = Duration.between(LocalDateTime.now(), expireAt);
        if (duration.isNegative() || duration.isZero()) {
            return Duration.ofHours(1);
        }
        return duration;
    }

    private String stockKey(Long itemId) {
        return STOCK_KEY_PREFIX + itemId;
    }

    private String userKey(Long itemId, Long memberId) {
        return USER_KEY_PREFIX + itemId + ":" + memberId;
    }
}
