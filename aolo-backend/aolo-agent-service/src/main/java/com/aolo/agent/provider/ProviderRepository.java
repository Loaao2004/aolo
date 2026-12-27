package com.aolo.agent.provider;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * agent_provider 数据访问（JdbcTemplate）。
 */
@Repository
public class ProviderRepository {

    private static final RowMapper<Provider> MAPPER = (rs, rowNum) -> {
        Provider p = new Provider();
        p.setId(rs.getLong("id"));
        p.setName(rs.getString("name"));
        p.setBaseUrl(rs.getString("base_url"));
        p.setModel(rs.getString("model"));
        p.setApiKeyCipher(rs.getString("api_key_cipher"));
        p.setApiKeyLast4(rs.getString("api_key_last4"));
        p.setWeight(rs.getInt("weight"));
        p.setTimeoutMs(rs.getInt("timeout_ms"));
        p.setEnabled(rs.getBoolean("enabled"));
        p.setSortOrder(rs.getInt("sort_order"));
        Timestamp created = rs.getTimestamp("created_at");
        Timestamp updated = rs.getTimestamp("updated_at");
        p.setCreatedAt(created == null ? null : created.toLocalDateTime());
        p.setUpdatedAt(updated == null ? null : updated.toLocalDateTime());
        return p;
    };

    private final JdbcTemplate jdbc;

    public ProviderRepository(@Qualifier("agentJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Provider> findAll() {
        return jdbc.query("SELECT * FROM agent_provider ORDER BY sort_order ASC, id ASC", MAPPER);
    }

    public Optional<Provider> findById(long id) {
        List<Provider> list = jdbc.query("SELECT * FROM agent_provider WHERE id = ?", MAPPER, id);
        return list.stream().findFirst();
    }

    public long insert(Provider p) {
        LocalDateTime now = LocalDateTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("INSERT INTO agent_provider "
                    + "(name, base_url, model, api_key_cipher, api_key_last4, weight, timeout_ms, enabled, sort_order, created_at, updated_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, p.getName());
            ps.setString(2, p.getBaseUrl());
            ps.setString(3, p.getModel());
            ps.setString(4, p.getApiKeyCipher());
            ps.setString(5, p.getApiKeyLast4());
            ps.setInt(6, p.getWeight());
            ps.setInt(7, p.getTimeoutMs());
            ps.setBoolean(8, p.isEnabled());
            ps.setInt(9, p.getSortOrder());
            ps.setTimestamp(10, Timestamp.valueOf(now));
            ps.setTimestamp(11, Timestamp.valueOf(now));
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0L : key.longValue();
    }

    public void update(Provider p) {
        jdbc.update("UPDATE agent_provider SET name = ?, base_url = ?, model = ?, api_key_cipher = ?, api_key_last4 = ?, "
                        + "weight = ?, timeout_ms = ?, enabled = ?, sort_order = ?, updated_at = ? WHERE id = ?",
                p.getName(), p.getBaseUrl(), p.getModel(), p.getApiKeyCipher(), p.getApiKeyLast4(),
                p.getWeight(), p.getTimeoutMs(), p.isEnabled(), p.getSortOrder(),
                Timestamp.valueOf(LocalDateTime.now()), p.getId());
    }

    public void updateEnabled(long id, boolean enabled) {
        jdbc.update("UPDATE agent_provider SET enabled = ?, updated_at = ? WHERE id = ?",
                enabled, Timestamp.valueOf(LocalDateTime.now()), id);
    }

    public void delete(long id) {
        jdbc.update("DELETE FROM agent_provider WHERE id = ?", id);
    }
}
