package com.aolo.trade.payment.gateway;

import com.aolo.trade.payment.config.AlipayProperties;
import com.alipay.api.AlipayApiException;
import com.alipay.api.AlipayClient;
import com.alipay.api.DefaultAlipayClient;
import com.alipay.api.domain.AlipayTradePagePayModel;
import com.alipay.api.domain.AlipayTradeQueryModel;
import com.alipay.api.domain.AlipayTradeRefundModel;
import com.alipay.api.internal.util.AlipaySignature;
import com.alipay.api.request.AlipayTradePagePayRequest;
import com.alipay.api.request.AlipayTradeQueryRequest;
import com.alipay.api.request.AlipayTradeRefundRequest;
import com.alipay.api.response.AlipayTradePagePayResponse;
import com.alipay.api.response.AlipayTradeQueryResponse;
import com.alipay.api.response.AlipayTradeRefundResponse;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.RoundingMode;
import java.util.Map;

/**
 * 支付宝电脑网站支付（沙箱/正式共用，网关地址由配置决定）。
 */
@Component
public class AlipaySandboxGateway implements PaymentGateway {

    public static final String CHANNEL = "ALIPAY";

    private static final String CHARSET = "utf-8";
    private static final String SIGN_TYPE = "RSA2";

    private final AlipayProperties properties;
    private volatile AlipayClient client;

    public AlipaySandboxGateway(AlipayProperties properties) {
        this.properties = properties;
    }

    @Override
    public String channel() {
        return CHANNEL;
    }

    @Override
    public boolean enabled() {
        return properties.isEnabled()
                && StringUtils.hasText(properties.getAppId())
                && StringUtils.hasText(properties.getPrivateKey())
                && StringUtils.hasText(properties.getAlipayPublicKey());
    }

    @Override
    public PaymentCreateResult create(PaymentCreateCommand command) {
        AlipayTradePagePayRequest request = new AlipayTradePagePayRequest();
        request.setNotifyUrl(properties.getNotifyUrl());
        String returnUrl = properties.getReturnUrl();
        if (StringUtils.hasText(returnUrl) && returnUrl.contains("{orderNo}")) {
            returnUrl = returnUrl.replace("{orderNo}", command.getOrderNo());
        }
        request.setReturnUrl(returnUrl);

        AlipayTradePagePayModel model = new AlipayTradePagePayModel();
        model.setOutTradeNo(command.getPaymentNo());
        model.setTotalAmount(command.getAmount().setScale(2, RoundingMode.HALF_UP).toPlainString());
        model.setSubject(command.getSubject());
        model.setProductCode("FAST_INSTANT_TRADE_PAY");
        model.setTimeoutExpress("30m");
        request.setBizModel(model);

        try {
            AlipayTradePagePayResponse response = client().pageExecute(request, "GET");
            String payUrl = response.getBody();
            if (!StringUtils.hasText(payUrl) || payUrl.startsWith("<")) {
                throw new BizException(ErrorCode.SERVER_ERROR, "支付宝收银台地址生成失败");
            }
            return new PaymentCreateResult(command.getPaymentNo(), CHANNEL, payUrl);
        } catch (AlipayApiException e) {
            throw new BizException(ErrorCode.SERVER_ERROR, "支付宝下单失败：" + e.getErrMsg());
        }
    }

    @Override
    public PaymentQueryResult query(String paymentNo) {
        AlipayTradeQueryRequest request = new AlipayTradeQueryRequest();
        AlipayTradeQueryModel model = new AlipayTradeQueryModel();
        model.setOutTradeNo(paymentNo);
        request.setBizModel(model);
        try {
            AlipayTradeQueryResponse response = client().execute(request);
            if (!response.isSuccess()) {
                throw new BizException(ErrorCode.CONFLICT, "支付宝订单查询失败：" + response.getSubMsg());
            }
            return new PaymentQueryResult(response.getTradeStatus(), response.getTradeNo());
        } catch (AlipayApiException e) {
            throw new BizException(ErrorCode.SERVER_ERROR, "支付宝订单查询异常：" + e.getErrMsg());
        }
    }

    @Override
    public RefundResult refund(RefundCommand command) {
        AlipayTradeRefundRequest request = new AlipayTradeRefundRequest();
        AlipayTradeRefundModel model = new AlipayTradeRefundModel();
        model.setOutTradeNo(command.getPaymentNo());
        model.setRefundAmount(command.getAmount().setScale(2, RoundingMode.HALF_UP).toPlainString());
        model.setOutRequestNo(command.getRefundNo());
        model.setRefundReason(command.getReason());
        request.setBizModel(model);
        try {
            AlipayTradeRefundResponse response = client().execute(request);
            if (response.isSuccess()) {
                return RefundResult.success(response.getTradeNo());
            }
            String message = StringUtils.hasText(response.getSubMsg()) ? response.getSubMsg() : response.getMsg();
            return RefundResult.failure(message);
        } catch (AlipayApiException e) {
            return RefundResult.failure(e.getErrMsg());
        }
    }

    @Override
    public boolean verifyNotify(Map<String, String> params) {
        if (!properties.getAppId().equals(params.get("app_id"))) {
            return false;
        }
        try {
            return AlipaySignature.rsaCheckV1(params, properties.getAlipayPublicKey(), CHARSET, SIGN_TYPE);
        } catch (AlipayApiException e) {
            return false;
        }
    }

    private AlipayClient client() {
        if (!enabled()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "支付宝支付未启用");
        }
        AlipayClient local = client;
        if (local == null) {
            synchronized (this) {
                local = client;
                if (local == null) {
                    local = new DefaultAlipayClient(properties.getGateway(), properties.getAppId(),
                            properties.getPrivateKey(), "json", CHARSET,
                            properties.getAlipayPublicKey(), SIGN_TYPE);
                    client = local;
                }
            }
        }
        return local;
    }
}
