package com.aolo.admin.ops;

import java.util.List;

/**
 * 运维监管接口返回模型（Java record 由 Jackson 直接序列化）。
 */
public final class OpsModels {

    private OpsModels() {
    }

    /** Grafana 看板入口。 */
    public record Dashboard(String key, String title, String uid, String path) {
    }

    /** 监控服务状态与可用看板。 */
    public record Status(boolean monitoringEnabled,
                         boolean grafanaReachable,
                         boolean prometheusReachable,
                         String message,
                         List<Dashboard> dashboards) {
    }

    /** 当前活动告警（中文状态/级别由后端映射，前端直接展示）。 */
    public record Alert(String name,
                        String state,
                        String stateLabel,
                        String severity,
                        String severityLabel,
                        String summary,
                        String activeAt) {
    }

    /** 告警中心返回（alerts 仅包含当前 firing/pending 的规则，totalRules 为已配置规则总数）。 */
    public record Alerts(boolean monitoringEnabled, String message, List<Alert> alerts, int totalRules) {
    }

    /** 内嵌票据签发结果。 */
    public record Ticket(long expiresInSeconds) {
    }
}
