package com.aolo.notify.notification;

import com.aolo.notify.web.BizException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 商家访问校验（只读 merchant_user / merchant 两张表），口径与单体 MerchantAccessService.requireActive 一致：
 * 账号须 NORMAL、商家主体须 APPROVED 且未逻辑删除，按 merchantId 归到商家共享收件箱；
 * 错误码/文案与单体一致（账号不存在 → 业务码 401；账号禁用 / 商家禁用 → 业务码 403）。
 */
@Component
public class MerchantAccessGuard {

    private final JdbcTemplate jdbcTemplate;

    public MerchantAccessGuard(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Long requireActiveMerchantId(Long merchantUserId) {
        List<String[]> rows = jdbcTemplate.query(
                "SELECT status, merchant_id FROM merchant_user WHERE id = ?",
                (rs, rowNum) -> new String[]{rs.getString("status"), rs.getString("merchant_id")}, merchantUserId);
        if (rows.isEmpty()) {
            throw new BizException(401, "未登录或 Token 失效");
        }
        String status = rows.get(0)[0];
        Long merchantId = Long.valueOf(rows.get(0)[1]);
        if (!"NORMAL".equals(status)) {
            throw new BizException(403, "商家账号已被禁用");
        }
        List<String> merchants = jdbcTemplate.query(
                "SELECT status FROM merchant WHERE id = ? AND deleted = 0",
                (rs, rowNum) -> rs.getString("status"), merchantId);
        if (merchants.isEmpty() || !"APPROVED".equals(merchants.get(0))) {
            throw new BizException(403, "商家已被禁用");
        }
        return merchantId;
    }
}
