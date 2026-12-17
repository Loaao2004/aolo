package com.aolo.notify;

import cn.dev33.satoken.stp.StpLogic;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 方案 B：通知微服务（独立部署，端口 8083）。
 * 职责：通知域完整能力——WebSocket 长连接维护与推送（订阅 Redis 频道 aolo:notify:push），
 * 以及三端通知 REST（列表/未读数/已读/全部已读，读写共享库 notification 表）。
 * 通知产出与落库仍在核心单体（事务内写 notification 并在提交后发布推送事件）；本服务不参与业务写事务、可水平扩展。
 */
@EnableScheduling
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
