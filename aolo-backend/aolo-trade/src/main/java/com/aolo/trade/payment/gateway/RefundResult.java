package com.aolo.trade.payment.gateway;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 渠道退款结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RefundResult {

    private boolean success;

    private String externalRefundNo;

    private String errorMsg;

    public static RefundResult success(String externalRefundNo) {
        return new RefundResult(true, externalRefundNo, null);
    }

    public static RefundResult failure(String errorMsg) {
        return new RefundResult(false, null, errorMsg);
    }
}
