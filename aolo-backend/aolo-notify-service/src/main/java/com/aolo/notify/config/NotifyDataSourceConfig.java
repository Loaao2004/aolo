package com.aolo.notify.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * 通知域数据源（Phase 3.2 起通知域独立 schema aolo_notify；Phase 3.3 起账户/RBAC 校验改调账户服务内部 API，
 * 通知服务不再直连业务主库，仅保留 aolo_notify 单数据源）。
 */
@Configuration
public class NotifyDataSourceConfig {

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
