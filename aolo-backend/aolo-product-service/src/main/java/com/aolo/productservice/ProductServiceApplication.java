package com.aolo.productservice;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Phase 3.4：商品域独立服务（端口 8085）。
 * 负责类目、SPU/SKU、图片、公开目录/店铺/首页、商家商品管理、平台商品审核与分类管理、文件上传（本地/OSS）与清理任务，
 * 以及供交易域调用的库存原子接口与商品/规格/隐藏分类内部 API（/internal/product/**）。
 */
@EnableScheduling
@SpringBootApplication(scanBasePackages = {
        "com.aolo.productservice", "com.aolo.product", "com.aolo.common", "com.aolo.client"})
@MapperScan(basePackages = "com.aolo.product", annotationClass = Mapper.class)
public class ProductServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProductServiceApplication.class, args);
    }
}
