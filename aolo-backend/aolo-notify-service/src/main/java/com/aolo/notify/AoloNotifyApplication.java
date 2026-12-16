package com.aolo.notify;

import cn.dev33.satoken.stp.StpLogic;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 方案 B：通知推送微服务（独立部署，端口 8083）。
 * 职责：维护 WebSocket 长连接、校验 Sa-Token 三端登录态、订阅 Redis 频道 aolo:notify:push 并下发通知。
 * 通知落库与查询/已读仍由核心单体提供，推送载荷由单体在事务提交后发布；本服务无业务写入、可水平扩展。
 */
@SpringBootApplication
public class AoloNotifyApplication {

    public static void main(String[] args) {
        SpringApplication.run(AoloNotifyApplication.class, args);
    }

    @Bean
    @Primary
    public StpLogic memberStpLogic() {
        return new StpLogic("member");
    }

    @Bean
    public StpLogic merchantStpLogic() {
        return new StpLogic("merchant");
    }

    @Bean
    public StpLogic platformStpLogic() {
        return new StpLogic("platform");
    }
}
