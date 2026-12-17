package com.aolo.notify.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * 通知域数据源（Phase 3.2）：
 * - 默认数据源 spring.datasource 仍指向业务主库（账户/RBAC 只读校验，Phase 3.3 改内部 API 后移除）；
 * - 通知域独立数据源 aolo.notify.datasource 指向独立 schema aolo_notify（notification 表归 notify 所有）。
 */
@Configuration
public class NotifyDataSourceConfig {

    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource.hikari")
    public DataSource dataSource(DataSourceProperties properties) {
        return properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean
    @Primary
    public JdbcTemplate jdbcTemplate(@Qualifier("dataSource") DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    @Bean("notifyDataSource")
    @ConfigurationProperties("aolo.notify.datasource")
    public DataSource notifyDataSource() {
        return DataSourceBuilder.create().type(HikariDataSource.class).build();
    }

    @Bean("notifyJdbcTemplate")
    public JdbcTemplate notifyJdbcTemplate(@Qualifier("notifyDataSource") DataSource notifyDataSource) {
        return new JdbcTemplate(notifyDataSource);
    }
}
