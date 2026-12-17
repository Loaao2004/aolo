package com.aolo;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Phase 3.5：核心单体收敛为 admin-bff 聚合层（平台/商家看板与导出只读聚合 + 账户 RBAC/审计代理）。
 * 交易/资金域已迁出为 aolo-trade-service（8086）、商品域为 aolo-product-service（8085）、
 * 账户域为 aolo-account-service（8084）；本服务不再打包 aolo-trade / aolo-integration。
 */
@SpringBootApplication
@MapperScan(basePackages = "com.aolo.admin", annotationClass = Mapper.class)
public class AoloApplication {

    public static void main(String[] args) {
        SpringApplication.run(AoloApplication.class, args);
    }
}
