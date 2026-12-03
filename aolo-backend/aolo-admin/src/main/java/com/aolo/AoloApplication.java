package com.aolo;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan(basePackages = "com.aolo", annotationClass = Mapper.class)
public class AoloApplication {

    public static void main(String[] args) {
        SpringApplication.run(AoloApplication.class, args);
    }
}
