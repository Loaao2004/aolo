package com.aolo.trade.payment.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 支付宝支付配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.payment.alipay")
public class AlipayProperties {

    /** 是否启用支付宝渠道。 */
    private boolean enabled = false;

    /** 是否沙箱环境。 */
    private boolean sandbox = true;

    private String appId;

    private String privateKey;

    private String alipayPublicKey;

    private String gateway = "https://openapi-sandbox.dl.alipaydev.com/gateway.do";

    private String notifyUrl;

    private String returnUrl;
}
