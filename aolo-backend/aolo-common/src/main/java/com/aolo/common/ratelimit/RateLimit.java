package com.aolo.common.ratelimit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口限流：基于 Redis 固定窗口计数，超限返回 HTTP 429。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /** 规则名，用于指标与 Redis key 前缀。 */
    String name();

    /** 窗口内最大请求数。 */
    int limit();

    /** 窗口秒数。 */
    int windowSeconds() default 60;

    /** 限流维度：按 IP（登录）或按 Token（业务接口）。 */
    Scope scope() default Scope.TOKEN;

    enum Scope {
        IP,
        TOKEN
    }
}
