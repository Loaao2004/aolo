package com.aolo.accountservice;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Phase 3.3：账户域独立服务（account + auth 合并部署，端口 8084）。
 * 负责三端登录/注册/改密、个人信息、买家地址、商家/子账号/店铺/入驻/处罚、平台 RBAC/账号/审计/审核历史，
 * 以及供其余服务调用的内部 API（/internal/account/**）。
 */
@SpringBootApplication(scanBasePackages = {
        "com.aolo.accountservice", "com.aolo.account", "com.aolo.auth", "com.aolo.common"})
@MapperScan(basePackages = "com.aolo.account", annotationClass = Mapper.class)
public class AccountServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AccountServiceApplication.class, args);
    }
}
