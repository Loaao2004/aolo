package com.aolo.agent.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * 智能客服独立数据源（schema aolo_agent），仅读写本域三张表。
 */
@Configuration
public class AgentDataSourceConfig {

    @Bean("agentDataSource")
    @ConfigurationProperties("aolo.agent.datasource")
    public DataSource agentDataSource() {
        return DataSourceBuilder.create().type(HikariDataSource.class).build();
    }

    @Bean("agentJdbcTemplate")
    public JdbcTemplate agentJdbcTemplate(@Qualifier("agentDataSource") DataSource agentDataSource) {
        return new JdbcTemplate(agentDataSource);
    }
}
