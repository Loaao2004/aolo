package com.aolo.trade.cart.vo;

import com.aolo.trade.port.dto.AddressInfo;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 结算预览。
 */
@Data
public class CheckoutPreviewVO {

    private List<CheckoutStoreGroupVO> groups = new ArrayList<>();
    private BigDecimal totalAmount = BigDecimal.ZERO;
    private BigDecimal shippingFee = BigDecimal.ZERO;
    private BigDecimal discountAmount = BigDecimal.ZERO;
    private BigDecimal payAmount = BigDecimal.ZERO;
    private Long memberCouponId;
    private String couponName;
    private Long defaultAddressId;
    private List<AddressInfo> addresses = new ArrayList<>();
}
