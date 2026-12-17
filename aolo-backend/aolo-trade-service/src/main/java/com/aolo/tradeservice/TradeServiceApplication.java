package com.aolo.tradeservice;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Phase 3.5：交易/资金域独立服务（端口 8086）。
 * 负责购物车、结算预览、订单/支付/预占、售后/退款、资金（佣金/结算/提现/钱包）、
 * 营销（优惠券/秒杀/Banner）、评价/收藏、通知 Outbox 投递与订单/售后定时任务；
 * 账户域/商品域分别经账户服务、商品服务内部 API 访问（aolo-integration 端口适配器 + aolo-clients HTTP 客户端）。
 */
@EnableScheduling
@SpringBootApplication(scanBasePackages = {
        "com.aolo.tradeservice", "com.aolo.trade", "com.aolo.integration", "com.aolo.client", "com.aolo.common"})
@MapperScan(basePackages = "com.aolo.trade", annotationClass = Mapper.class)
public class TradeServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(TradeServiceApplication.class, args);
    }
}
