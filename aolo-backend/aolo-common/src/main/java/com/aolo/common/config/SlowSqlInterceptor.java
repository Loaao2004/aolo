package com.aolo.common.config;

import com.aolo.common.metrics.BusinessMetrics;
import lombok.extern.slf4j.Slf4j;
import jakarta.annotation.PostConstruct;
import org.apache.ibatis.cache.CacheKey;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 慢 SQL 日志：超过阈值时输出耗时、语句 ID 与压缩后的 SQL。
 */
@Slf4j
@Component
@Intercepts({
        @Signature(type = Executor.class, method = "query",
                args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class}),
        @Signature(type = Executor.class, method = "query",
                args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class,
                        CacheKey.class, BoundSql.class}),
        @Signature(type = Executor.class, method = "update",
                args = {MappedStatement.class, Object.class})
})
public class SlowSqlInterceptor implements Interceptor {

    @Value("${app.slow-sql.threshold-ms:500}")
    private long thresholdMs;

    private final ObjectProvider<BusinessMetrics> metricsProvider;

    public SlowSqlInterceptor(ObjectProvider<BusinessMetrics> metricsProvider) {
        this.metricsProvider = metricsProvider;
    }

    @PostConstruct
    public void init() {
        log.info("慢 SQL 拦截器已启用，阈值 {} ms", thresholdMs);
    }

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        if (thresholdMs <= 0) {
            return invocation.proceed();
        }
        long start = System.nanoTime();
        MappedStatement statement = (MappedStatement) invocation.getArgs()[0];
        try {
            return invocation.proceed();
        } finally {
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            if (elapsedMs >= thresholdMs) {
                metricsProvider.ifAvailable(BusinessMetrics::slowSql);
                Object parameter = invocation.getArgs().length > 1 ? invocation.getArgs()[1] : null;
                log.warn("慢 SQL: {} ms, id={}, sql={}", elapsedMs, statement.getId(), compactSql(statement, parameter));
            }
        }
    }

    private String compactSql(MappedStatement statement, Object parameter) {
        try {
            BoundSql boundSql = statement.getBoundSql(parameter);
            return boundSql.getSql().replaceAll("\\s+", " ").trim();
        } catch (Exception e) {
            return "<unavailable>";
        }
    }
}
