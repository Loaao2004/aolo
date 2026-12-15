package com.aolo.common.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * 业务指标（Prometheus 命名：点号转下划线并追加 _total）。
 * 订单/支付/售后/秒杀/导出/缓存/慢 SQL。
 */
@Component
public class BusinessMetrics {

    private final MeterRegistry registry;

    public BusinessMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void orderCreated() {
        registry.counter("aolo.order.created").increment();
    }

    public void paymentSuccess() {
        registry.counter("aolo.payment.success").increment();
    }

    public void afterSaleArbitrate(String decision) {
        registry.counter("aolo.after_sale.arbitrate", "decision", decision).increment();
    }

    public void seckillOrder(String result) {
        registry.counter("aolo.seckill.order", "result", result).increment();
    }

    public void export(String type) {
        registry.counter("aolo.export", "type", type).increment();
    }

    public void cacheHit() {
        registry.counter("aolo.cache.requests", "result", "hit").increment();
    }

    public void cacheMiss() {
        registry.counter("aolo.cache.requests", "result", "miss").increment();
    }

    public void slowSql() {
        registry.counter("aolo.slow_sql").increment();
    }

    public void rateLimited(String rule) {
        registry.counter("aolo.rate.limited", "rule", rule).increment();
    }
}
