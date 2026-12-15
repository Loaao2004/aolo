package com.aolo.trade.order.service;

import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.account.member.entity.MemberAddress;
import com.aolo.account.member.mapper.MemberAddressMapper;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.metrics.BusinessMetrics;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.product.category.service.CategoryService;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.entity.ProductSku;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.product.spu.mapper.ProductSkuMapper;
import com.aolo.trade.cart.entity.CartItem;
import com.aolo.trade.commission.service.CommissionService;
import com.aolo.trade.coupon.service.CouponService;
import com.aolo.trade.cart.mapper.CartItemMapper;
import com.aolo.trade.order.dto.OrderCreateDTO;
import com.aolo.trade.order.entity.OrderItem;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.entity.Payment;
import com.aolo.trade.order.entity.StockReservation;
import com.aolo.trade.order.mapper.OrderItemMapper;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.aolo.trade.order.mapper.PaymentMapper;
import com.aolo.trade.order.mapper.StockReservationMapper;
import com.aolo.trade.order.vo.OrderCreateVO;
import com.aolo.trade.order.vo.OrderItemVO;
import com.aolo.trade.order.vo.OrderMainVO;
import com.aolo.trade.order.vo.OrderPayVO;
import com.aolo.trade.order.vo.OrderSubVO;
import com.aolo.trade.order.vo.PaymentChannelVO;
import com.aolo.trade.order.vo.PaymentInfoVO;
import com.aolo.trade.payment.gateway.PaymentGatewayRegistry;
import com.aolo.trade.seckill.service.SeckillStockService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 买家订单服务。
 */
@Slf4j
@Service
public class OrderService {

    private static final int ORDER_EXPIRE_MINUTES = 30;
    private static final DateTimeFormatter NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final OrderMainMapper orderMainMapper;
    private final OrderSubMapper orderSubMapper;
    private final OrderItemMapper orderItemMapper;
    private final StockReservationMapper stockReservationMapper;
    private final PaymentMapper paymentMapper;
    private final CartItemMapper cartItemMapper;
    private final MemberAddressMapper memberAddressMapper;
    private final ProductMapper productMapper;
    private final ProductSkuMapper productSkuMapper;
    private final StoreMapper storeMapper;
    private final MerchantAccessService merchantAccessService;
    private final CategoryService categoryService;
    private final CommissionService commissionService;
    private final PaymentGatewayRegistry paymentGatewayRegistry;
    private final CouponService couponService;
    private final SeckillStockService seckillStockService;
    private final BusinessMetrics metrics;

    public OrderService(OrderMainMapper orderMainMapper,
                        OrderSubMapper orderSubMapper,
                        OrderItemMapper orderItemMapper,
                        StockReservationMapper stockReservationMapper,
                        PaymentMapper paymentMapper,
                        CartItemMapper cartItemMapper,
                        MemberAddressMapper memberAddressMapper,
                        ProductMapper productMapper,
                        ProductSkuMapper productSkuMapper,
                        StoreMapper storeMapper,
                        MerchantAccessService merchantAccessService,
                        CategoryService categoryService,
                        CommissionService commissionService,
                        PaymentGatewayRegistry paymentGatewayRegistry,
                        CouponService couponService,
                        SeckillStockService seckillStockService,
                        BusinessMetrics metrics) {
        this.orderMainMapper = orderMainMapper;
        this.orderSubMapper = orderSubMapper;
        this.orderItemMapper = orderItemMapper;
        this.stockReservationMapper = stockReservationMapper;
        this.paymentMapper = paymentMapper;
        this.cartItemMapper = cartItemMapper;
        this.memberAddressMapper = memberAddressMapper;
        this.productMapper = productMapper;
        this.productSkuMapper = productSkuMapper;
        this.storeMapper = storeMapper;
        this.merchantAccessService = merchantAccessService;
        this.categoryService = categoryService;
        this.commissionService = commissionService;
        this.paymentGatewayRegistry = paymentGatewayRegistry;
        this.couponService = couponService;
        this.seckillStockService = seckillStockService;
        this.metrics = metrics;
    }

    @Transactional
    public OrderCreateVO create(Long memberId, OrderCreateDTO dto) {
        OrderMain existing = orderMainMapper.selectOne(new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getRequestId, dto.getRequestId()));
        if (existing != null) {
            if (!memberId.equals(existing.getMemberId())) {
                throw new BizException(ErrorCode.CONFLICT, "requestId 已被使用");
            }
            return new OrderCreateVO(existing.getOrderNo(), existing.getPayAmount(),
                    existing.getCreateTime().plusMinutes(ORDER_EXPIRE_MINUTES));
        }

        // 锁定勾选的购物车行，避免同一批商品被两个不同 requestId 的请求同时结算
        List<CartItem> cartItems = cartItemMapper.selectList(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getMemberId, memberId)
                .eq(CartItem::getChecked, true)
                .last("FOR UPDATE"));
        if (cartItems.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择要结算的商品");
        }

        MemberAddress address = resolveAddress(memberId, dto.getAddressId());
        List<CheckoutLine> lines = new ArrayList<>();
        for (CartItem cartItem : cartItems) {
            Product product = productMapper.selectById(cartItem.getProductId());
            ProductSku sku = productSkuMapper.selectById(cartItem.getSkuId());
            Store store = product == null ? null : storeMapper.selectById(product.getStoreId());
            int quantity = cartItem.getQuantity() == null ? 0 : cartItem.getQuantity();
            String reason = invalidReason(product, sku, store, quantity);
            if (reason != null) {
                throw new BizException(ErrorCode.CONFLICT, reason);
            }
            lines.add(new CheckoutLine(cartItem, product, sku, store, quantity, sku.getPrice()));
        }

        BigDecimal goodsTotal = lines.stream()
                .map(line -> line.price().multiply(BigDecimal.valueOf(line.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<Long, BigDecimal> storeTotals = new LinkedHashMap<>();
        for (CheckoutLine line : lines) {
            BigDecimal lineTotal = line.price().multiply(BigDecimal.valueOf(line.quantity()));
            storeTotals.merge(line.product().getStoreId(), lineTotal, BigDecimal::add);
        }
        CouponService.CouponUseResult couponUse = dto.getMemberCouponId() == null
                ? null
                : couponService.validateForOrder(memberId, dto.getMemberCouponId(), goodsTotal, storeTotals);
        BigDecimal discountAmount = couponUse == null ? BigDecimal.ZERO : couponUse.discountAmount();
        Map<Long, BigDecimal> storeDiscounts = allocateDiscount(storeTotals, discountAmount, couponUse);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expireTime = now.plusMinutes(ORDER_EXPIRE_MINUTES);

        OrderMain order = new OrderMain();
        order.setOrderNo(generateNo("O"));
        order.setRequestId(dto.getRequestId());
        order.setMemberId(memberId);
        order.setTotalAmount(BigDecimal.ZERO);
        order.setShippingFee(BigDecimal.ZERO);
        order.setPayAmount(BigDecimal.ZERO);
        order.setMemberCouponId(couponUse == null ? null : couponUse.memberCoupon().getId());
        order.setDiscountAmount(discountAmount);
        order.setStatus("UNPAID");
        order.setCancelReason("");
        order.setReceiverName(address.getReceiverName());
        order.setReceiverPhone(address.getReceiverPhone());
        order.setReceiverProvince(address.getProvince());
        order.setReceiverCity(address.getCity());
        order.setReceiverDistrict(address.getDistrict());
        order.setReceiverDetail(address.getDetailAddress());
        order.setRemark(dto.getRemark() == null ? "" : dto.getRemark());
        try {
            orderMainMapper.insert(order);
        } catch (DuplicateKeyException e) {
            // 并发提交同一个 requestId 时，数据库唯一索引会拦截，返回已生成的订单
            OrderMain concurrent = orderMainMapper.selectOne(new LambdaQueryWrapper<OrderMain>()
                    .eq(OrderMain::getRequestId, dto.getRequestId())
                    .last("FOR UPDATE"));
            if (concurrent != null) {
                if (!memberId.equals(concurrent.getMemberId())) {
                    throw new BizException(ErrorCode.CONFLICT, "requestId 已被使用");
                }
                return new OrderCreateVO(concurrent.getOrderNo(), concurrent.getPayAmount(),
                        concurrent.getCreateTime().plusMinutes(ORDER_EXPIRE_MINUTES));
            }
            throw new BizException(ErrorCode.CONFLICT, "请求正在处理中，请稍后重试");
        }

        Map<Long, List<CheckoutLine>> groups = new LinkedHashMap<>();
        for (CheckoutLine line : lines) {
            groups.computeIfAbsent(line.product().getStoreId(), key -> new ArrayList<>()).add(line);
        }

        BigDecimal total = BigDecimal.ZERO;
        BigDecimal shippingTotal = BigDecimal.ZERO;
        List<Long> cartIds = new ArrayList<>();
        for (Map.Entry<Long, List<CheckoutLine>> entry : groups.entrySet()) {
            List<CheckoutLine> storeLines = entry.getValue();
            Store store = storeLines.get(0).store();

            OrderSub sub = new OrderSub();
            sub.setSubOrderNo(generateNo("S"));
            sub.setMainOrderId(order.getId());
            sub.setStoreId(entry.getKey());
            sub.setMerchantId(store.getMerchantId());
            sub.setTotalAmount(BigDecimal.ZERO);
            sub.setShippingFee(BigDecimal.ZERO);
            sub.setPayAmount(BigDecimal.ZERO);
            sub.setStatus("UNPAID");
            sub.setLogisticsCompany("");
            sub.setLogisticsNo("");
            sub.setCancelReason("");
            orderSubMapper.insert(sub);

            BigDecimal storeTotal = BigDecimal.ZERO;
            for (CheckoutLine line : storeLines) {
                int locked = productSkuMapper.lockStock(line.sku().getId(), line.quantity());
                if (locked == 0) {
                    throw new BizException(ErrorCode.CONFLICT, "商品库存不足：" + line.product().getName());
                }

                BigDecimal lineTotal = line.price().multiply(BigDecimal.valueOf(line.quantity()));
                OrderItem item = new OrderItem();
                item.setOrderSubId(sub.getId());
                item.setMainOrderId(order.getId());
                item.setProductId(line.product().getId());
                item.setSkuId(line.sku().getId());
                item.setProductName(line.product().getName());
                item.setSkuSpec(line.sku().getSpecText() == null ? "" : line.sku().getSpecText());
                item.setProductImage(line.product().getMainImage() == null ? "" : line.product().getMainImage());
                item.setPrice(line.price());
                item.setQuantity(line.quantity());
                item.setTotalAmount(lineTotal);
                orderItemMapper.insert(item);

                StockReservation reservation = new StockReservation();
                reservation.setReservationNo(generateNo("R"));
                reservation.setMainOrderId(order.getId());
                reservation.setSubOrderId(sub.getId());
                reservation.setOrderItemId(item.getId());
                reservation.setSkuId(line.sku().getId());
                reservation.setQuantity(line.quantity());
                reservation.setStatus("LOCKED");
                reservation.setExpireTime(expireTime);
                stockReservationMapper.insert(reservation);

                storeTotal = storeTotal.add(lineTotal);
                cartIds.add(line.cartItem().getId());
            }

            sub.setTotalAmount(storeTotal);
            BigDecimal shipping = FreightCalculator.calculate(store, storeTotal);
            sub.setShippingFee(shipping);
            sub.setPayAmount(storeTotal.subtract(
                            storeDiscounts.getOrDefault(entry.getKey(), BigDecimal.ZERO))
                    .max(BigDecimal.ZERO)
                    .add(shipping));
            orderSubMapper.updateById(sub);
            total = total.add(storeTotal);
            shippingTotal = shippingTotal.add(shipping);
        }

        order.setTotalAmount(total);
        order.setShippingFee(shippingTotal);
        order.setDiscountAmount(discountAmount);
        BigDecimal payAmount = total.add(shippingTotal).subtract(discountAmount).max(BigDecimal.ZERO);
        order.setPayAmount(payAmount);
        orderMainMapper.updateById(order);
        if (couponUse != null) {
            couponService.markUsed(couponUse.memberCoupon().getId(), order.getId(), discountAmount);
        }
        cartItemMapper.deleteBatchIds(cartIds);
        metrics.orderCreated();
        return new OrderCreateVO(order.getOrderNo(), payAmount, expireTime);
    }

    public PageResult<OrderMainVO> page(Long memberId, String status, PageQuery pageQuery) {
        Page<OrderMain> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<OrderMain> wrapper = new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getMemberId, memberId);
        if (StringUtils.hasText(status)) {
            wrapper.eq(OrderMain::getStatus, status);
        }
        wrapper.orderByDesc(OrderMain::getCreateTime);

        Page<OrderMain> result = orderMainMapper.selectPage(page, wrapper);
        List<OrderMainVO> list = toVOs(result.getRecords());
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    public OrderMainVO detail(Long memberId, String orderNo) {
        return toVO(getByOrderNo(memberId, orderNo));
    }

    /**
     * 平台监管用：不限制买家。
     */
    public OrderMainVO detailByOrderNo(String orderNo) {
        OrderMain order = orderMainMapper.selectOne(new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getOrderNo, orderNo));
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "订单不存在");
        }
        return toVO(order);
    }

    public PaymentInfoVO paymentInfo(Long memberId, String orderNo) {
        OrderMain order = getByOrderNo(memberId, orderNo);
        PaymentInfoVO vo = new PaymentInfoVO();
        vo.setOrderNo(order.getOrderNo());
        vo.setAmount(order.getPayAmount());
        if ("UNPAID".equals(order.getStatus())) {
            vo.setStatus("UNPAID");
            if (order.getCreateTime() != null) {
                vo.setExpireTime(order.getCreateTime().plusMinutes(ORDER_EXPIRE_MINUTES));
            }
        } else if ("CLOSED".equals(order.getStatus())) {
            vo.setStatus("CANCELLED");
        } else {
            vo.setStatus("PAID");
        }
        vo.setChannels(List.of(
                new PaymentChannelVO("MOCK", "模拟支付", paymentGatewayRegistry.isEnabled("MOCK")),
                new PaymentChannelVO("ALIPAY", "支付宝", paymentGatewayRegistry.isEnabled("ALIPAY")),
                new PaymentChannelVO("WECHAT", "微信支付", paymentGatewayRegistry.isEnabled("WECHAT"))));
        return vo;
    }

    public OrderMain getMemberOrder(Long memberId, String orderNo) {
        return getByOrderNo(memberId, orderNo);
    }

    /**
     * 校验订单可支付：存在、属于买家、未支付、未超时、商家可用。
     */
    public OrderMain getPayableOrder(Long memberId, String orderNo) {
        OrderMain order = getByOrderNo(memberId, orderNo);
        if ("PAID".equals(order.getStatus())) {
            return order;
        }
        if (!"UNPAID".equals(order.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前订单不能支付");
        }
        LocalDateTime now = LocalDateTime.now();
        if (order.getCreateTime() != null
                && !order.getCreateTime().plusMinutes(ORDER_EXPIRE_MINUTES).isAfter(now)) {
            throw new BizException(ErrorCode.CONFLICT, "订单已超过支付时限，无法支付");
        }
        List<OrderSub> orderSubs = orderSubMapper.selectList(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMainOrderId, order.getId()));
        for (OrderSub sub : orderSubs) {
            if (!merchantAccessService.isApprovedMerchant(sub.getMerchantId())) {
                throw new BizException(ErrorCode.CONFLICT, "商家已被禁用，订单无法支付");
            }
        }
        return order;
    }

    public String generatePaymentNo() {
        return generateNo("P");
    }

    public String generateAfterSaleNo() {
        return generateNo("AS");
    }

    public String generateRefundNo() {
        return generateNo("RF");
    }

    @Transactional
    public OrderPayVO pay(Long memberId, String orderNo) {
        OrderMain order = getByOrderNo(memberId, orderNo);
        if ("PAID".equals(order.getStatus())) {
            Payment paid = paymentMapper.selectOne(new LambdaQueryWrapper<Payment>()
                    .eq(Payment::getMainOrderId, order.getId())
                    .eq(Payment::getStatus, "PAID")
                    .orderByDesc(Payment::getId)
                    .last("LIMIT 1"));
            return new OrderPayVO(paid == null ? "" : paid.getPaymentNo(),
                    paid == null ? order.getPayTime() : paid.getPayTime());
        }
        if (!"UNPAID".equals(order.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前订单不能支付");
        }

        LocalDateTime now = LocalDateTime.now();
        if (order.getCreateTime() != null
                && !order.getCreateTime().plusMinutes(ORDER_EXPIRE_MINUTES).isAfter(now)) {
            throw new BizException(ErrorCode.CONFLICT, "订单已超过支付时限，无法支付");
        }
        List<OrderSub> orderSubs = orderSubMapper.selectList(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMainOrderId, order.getId()));
        for (OrderSub sub : orderSubs) {
            if (!merchantAccessService.isApprovedMerchant(sub.getMerchantId())) {
                throw new BizException(ErrorCode.CONFLICT, "商家已被禁用，订单无法支付");
            }
        }

        Payment payment = new Payment();
        payment.setPaymentNo(generateNo("P"));
        payment.setMainOrderId(order.getId());
        payment.setAmount(order.getPayAmount());
        payment.setChannel("MOCK");
        payment.setStatus("UNPAID");
        paymentMapper.insert(payment);

        int updated = orderMainMapper.update(null, new LambdaUpdateWrapper<OrderMain>()
                .eq(OrderMain::getId, order.getId())
                .eq(OrderMain::getStatus, "UNPAID")
                .ge(OrderMain::getCreateTime, now.minusMinutes(ORDER_EXPIRE_MINUTES))
                .set(OrderMain::getStatus, "PAID")
                .set(OrderMain::getPayTime, now));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "订单状态已变化，支付失败");
        }

        orderSubMapper.update(null, new LambdaUpdateWrapper<OrderSub>()
                .eq(OrderSub::getMainOrderId, order.getId())
                .eq(OrderSub::getStatus, "UNPAID")
                .set(OrderSub::getStatus, "TO_SHIP"));

        List<StockReservation> reservations = stockReservationMapper.selectList(
                new LambdaQueryWrapper<StockReservation>()
                        .eq(StockReservation::getMainOrderId, order.getId())
                        .eq(StockReservation::getStatus, "LOCKED"));
        for (StockReservation reservation : reservations) {
            int confirmed = productSkuMapper.confirmStock(reservation.getSkuId(), reservation.getQuantity());
            if (confirmed == 0) {
                throw new BizException(ErrorCode.CONFLICT, "库存扣减失败");
            }
            reservation.setStatus("DEDUCTED");
            stockReservationMapper.updateById(reservation);
        }

        payment.setStatus("PAID");
        payment.setPayTime(now);
        payment.setCallbackTime(now);
        paymentMapper.updateById(payment);

        commissionService.createRecordsForOrder(order.getId());
        metrics.paymentSuccess();
        return new OrderPayVO(payment.getPaymentNo(), now);
    }

    /**
     * 渠道支付成功后推进订单状态，回调重放时幂等。
     */
    @Transactional
    public void markPaidFromGateway(String paymentNo, String externalTradeNo, LocalDateTime payTime) {
        Payment payment = paymentMapper.selectOne(new LambdaQueryWrapper<Payment>()
                .eq(Payment::getPaymentNo, paymentNo)
                .last("FOR UPDATE"));
        if (payment == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "支付单不存在");
        }
        if ("PAID".equals(payment.getStatus())) {
            return;
        }
        OrderMain order = orderMainMapper.selectOne(new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getId, payment.getMainOrderId())
                .last("FOR UPDATE"));
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "订单不存在");
        }

        LocalDateTime now = payTime == null ? LocalDateTime.now() : payTime;
        payment.setExternalTradeNo(externalTradeNo);
        payment.setNotifyTime(LocalDateTime.now());

        if ("PAID".equals(order.getStatus()) || "COMPLETED".equals(order.getStatus())) {
            payment.setStatus("PAID");
            if (payment.getPayTime() == null) {
                payment.setPayTime(now);
            }
            payment.setCallbackTime(LocalDateTime.now());
            paymentMapper.updateById(payment);
            return;
        }
        if (!"UNPAID".equals(order.getStatus())) {
            // 订单已关闭但渠道已收款：保留 PAID 记录用于后续退款对账
            payment.setStatus("PAID");
            payment.setPayTime(now);
            payment.setCallbackTime(LocalDateTime.now());
            paymentMapper.updateById(payment);
            log.warn("订单已关闭但收到支付成功通知，orderNo={}, paymentNo={}", order.getOrderNo(), paymentNo);
            return;
        }

        int updated = orderMainMapper.update(null, new LambdaUpdateWrapper<OrderMain>()
                .eq(OrderMain::getId, order.getId())
                .eq(OrderMain::getStatus, "UNPAID")
                .set(OrderMain::getStatus, "PAID")
                .set(OrderMain::getPayTime, now));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "订单状态已变化，支付失败");
        }

        orderSubMapper.update(null, new LambdaUpdateWrapper<OrderSub>()
                .eq(OrderSub::getMainOrderId, order.getId())
                .eq(OrderSub::getStatus, "UNPAID")
                .set(OrderSub::getStatus, "TO_SHIP"));

        List<StockReservation> reservations = stockReservationMapper.selectList(
                new LambdaQueryWrapper<StockReservation>()
                        .eq(StockReservation::getMainOrderId, order.getId())
                        .eq(StockReservation::getStatus, "LOCKED"));
        for (StockReservation reservation : reservations) {
            int confirmed = productSkuMapper.confirmStock(reservation.getSkuId(), reservation.getQuantity());
            if (confirmed == 0) {
                throw new BizException(ErrorCode.CONFLICT, "库存扣减失败");
            }
            reservation.setStatus("DEDUCTED");
            stockReservationMapper.updateById(reservation);
        }

        payment.setStatus("PAID");
        payment.setPayTime(now);
        payment.setCallbackTime(LocalDateTime.now());
        paymentMapper.updateById(payment);

        commissionService.createRecordsForOrder(order.getId());
    }

    @Transactional
    public void confirmReceipt(Long memberId, String orderNo, String subOrderNo) {
        // 锁定主订单，避免两个子订单同时确认时都认为对方尚未完成
        OrderMain order = getByOrderNoForUpdate(memberId, orderNo);
        OrderSub sub = orderSubMapper.selectOne(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getSubOrderNo, subOrderNo)
                .eq(OrderSub::getMainOrderId, order.getId()));
        if (sub == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "子订单不存在");
        }
        if (!"SHIPPED".equals(sub.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前子订单不能确认收货");
        }

        LocalDateTime now = LocalDateTime.now();
        int updated = orderSubMapper.update(null, new LambdaUpdateWrapper<OrderSub>()
                .eq(OrderSub::getId, sub.getId())
                .eq(OrderSub::getStatus, "SHIPPED")
                .set(OrderSub::getStatus, "COMPLETED")
                .set(OrderSub::getReceiveTime, now));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "订单状态已变化，确认收货失败");
        }

        Long unfinished = orderSubMapper.selectCount(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMainOrderId, order.getId())
                .notIn(OrderSub::getStatus, "COMPLETED", "CANCELLED"));
        if (unfinished == null || unfinished == 0) {
            orderMainMapper.update(null, new LambdaUpdateWrapper<OrderMain>()
                    .eq(OrderMain::getId, order.getId())
                    .eq(OrderMain::getStatus, "PAID")
                    .set(OrderMain::getStatus, "COMPLETED"));
        }
    }

    @Transactional
    public void cancel(Long memberId, String orderNo) {
        OrderMain order = getByOrderNo(memberId, orderNo);
        if ("CLOSED".equals(order.getStatus())) {
            return;
        }
        if (!"UNPAID".equals(order.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前订单不能取消");
        }
        if (!cancelInternal(order, "买家取消")) {
            throw new BizException(ErrorCode.CONFLICT, "订单状态已变化，取消失败");
        }
    }

    @Transactional
    public void cancelTimeout(OrderMain order) {
        if (!"UNPAID".equals(order.getStatus())) {
            return;
        }
        cancelInternal(order, "超时未支付");
    }

    private boolean cancelInternal(OrderMain order, String reason) {
        LocalDateTime now = LocalDateTime.now();
        int updated = orderMainMapper.update(null, new LambdaUpdateWrapper<OrderMain>()
                .eq(OrderMain::getId, order.getId())
                .eq(OrderMain::getStatus, "UNPAID")
                .set(OrderMain::getStatus, "CLOSED")
                .set(OrderMain::getCloseTime, now)
                .set(OrderMain::getCancelReason, reason));
        if (updated == 0) {
            return false;
        }

        orderSubMapper.update(null, new LambdaUpdateWrapper<OrderSub>()
                .eq(OrderSub::getMainOrderId, order.getId())
                .eq(OrderSub::getStatus, "UNPAID")
                .set(OrderSub::getStatus, "CANCELLED")
                .set(OrderSub::getCancelReason, reason));

        List<StockReservation> reservations = stockReservationMapper.selectList(
                new LambdaQueryWrapper<StockReservation>()
                        .eq(StockReservation::getMainOrderId, order.getId())
                        .eq(StockReservation::getStatus, "LOCKED"));
        for (StockReservation reservation : reservations) {
            int released = productSkuMapper.releaseStock(reservation.getSkuId(), reservation.getQuantity());
            if (released == 0) {
                throw new BizException(ErrorCode.CONFLICT, "库存释放失败");
            }
            reservation.setStatus("RELEASED");
            stockReservationMapper.updateById(reservation);
        }
        couponService.releaseCoupon(order.getMemberCouponId(), order.getId());
        seckillStockService.releaseOrder(order.getOrderNo());
        return true;
    }

    private OrderMain getByOrderNo(Long memberId, String orderNo) {
        OrderMain order = orderMainMapper.selectOne(new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getOrderNo, orderNo)
                .eq(OrderMain::getMemberId, memberId));
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "订单不存在");
        }
        return order;
    }

    private OrderMain getByOrderNoForUpdate(Long memberId, String orderNo) {
        OrderMain order = orderMainMapper.selectOne(new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getOrderNo, orderNo)
                .eq(OrderMain::getMemberId, memberId)
                .last("FOR UPDATE"));
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "订单不存在");
        }
        return order;
    }

    private MemberAddress resolveAddress(Long memberId, Long addressId) {
        MemberAddress address;
        if (addressId != null) {
            address = memberAddressMapper.selectById(addressId);
            if (address == null || !memberId.equals(address.getMemberId())) {
                throw new BizException(ErrorCode.NOT_FOUND, "收货地址不存在");
            }
        } else {
            address = memberAddressMapper.selectOne(new LambdaQueryWrapper<MemberAddress>()
                    .eq(MemberAddress::getMemberId, memberId)
                    .eq(MemberAddress::getIsDefault, true)
                    .last("LIMIT 1"));
            if (address == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "请先选择收货地址");
            }
        }
        return address;
    }

    private String invalidReason(Product product, ProductSku sku, Store store, int quantity) {
        if (product == null) {
            return "商品已删除";
        }
        if (!"APPROVED".equals(product.getAuditStatus()) || !"ON_SALE".equals(product.getSaleStatus())) {
            return "商品已下架";
        }
        if (categoryService.hiddenCategoryIds().contains(product.getCategoryId())) {
            return "商品分类已禁用";
        }
        if (sku == null || !"NORMAL".equals(sku.getStatus())) {
            return "SKU 已停用";
        }
        if (store == null || !"OPEN".equals(store.getStatus())) {
            return "店铺已关闭";
        }
        if (!merchantAccessService.isApprovedMerchant(store.getMerchantId())) {
            return "商家已被禁用";
        }
        if (availableStock(sku) < quantity) {
            return "库存不足";
        }
        return null;
    }

    private int availableStock(ProductSku sku) {
        if (sku == null || sku.getStock() == null) {
            return 0;
        }
        int locked = sku.getLockedStock() == null ? 0 : sku.getLockedStock();
        return Math.max(0, sku.getStock() - locked);
    }

    private List<OrderMainVO> toVOs(List<OrderMain> orders) {
        if (orders.isEmpty()) {
            return List.of();
        }
        List<Long> mainIds = orders.stream().map(OrderMain::getId).toList();
        List<OrderSub> allSubs = orderSubMapper.selectList(new LambdaQueryWrapper<OrderSub>()
                .in(OrderSub::getMainOrderId, mainIds)
                .orderByAsc(OrderSub::getId));
        Map<Long, List<OrderSub>> subsByMain = allSubs.stream()
                .collect(Collectors.groupingBy(OrderSub::getMainOrderId));
        Set<Long> storeIds = allSubs.stream().map(OrderSub::getStoreId).collect(Collectors.toSet());
        Map<Long, Store> storeMap = storeIds.isEmpty() ? Map.of()
                : storeMapper.selectBatchIds(storeIds).stream()
                .collect(Collectors.toMap(Store::getId, Function.identity()));
        Set<Long> subIds = allSubs.stream().map(OrderSub::getId).collect(Collectors.toSet());
        Map<Long, List<OrderItem>> itemsBySub = subIds.isEmpty() ? Map.of()
                : orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .in(OrderItem::getOrderSubId, subIds)
                .orderByAsc(OrderItem::getId)).stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderSubId));
        return orders.stream()
                .map(order -> toVO(order, subsByMain.getOrDefault(order.getId(), List.of()), storeMap, itemsBySub))
                .toList();
    }

    private OrderMainVO toVO(OrderMain order) {
        return toVOs(List.of(order)).get(0);
    }

    private OrderMainVO toVO(OrderMain order, List<OrderSub> subs, Map<Long, Store> storeMap,
                             Map<Long, List<OrderItem>> itemsBySub) {
        OrderMainVO vo = new OrderMainVO();
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setStatus(order.getStatus());
        vo.setTotalAmount(order.getTotalAmount());
        vo.setShippingFee(order.getShippingFee());
        vo.setPayAmount(order.getPayAmount());
        vo.setDiscountAmount(order.getDiscountAmount());
        vo.setReceiverName(order.getReceiverName());
        vo.setReceiverPhone(order.getReceiverPhone());
        vo.setReceiverAddress(joinAddress(order));
        vo.setRemark(order.getRemark());
        vo.setCreateTime(order.getCreateTime());
        vo.setPayTime(order.getPayTime());
        vo.setCloseTime(order.getCloseTime());
        if ("UNPAID".equals(order.getStatus()) && order.getCreateTime() != null) {
            vo.setExpireTime(order.getCreateTime().plusMinutes(ORDER_EXPIRE_MINUTES));
        }

        List<OrderSubVO> subVOs = new ArrayList<>();
        for (OrderSub sub : subs) {
            OrderSubVO subVO = new OrderSubVO();
            subVO.setId(sub.getId());
            subVO.setSubOrderNo(sub.getSubOrderNo());
            subVO.setStoreId(sub.getStoreId());
            Store store = storeMap.get(sub.getStoreId());
            subVO.setStoreName(store == null ? null : store.getStoreName());
            subVO.setStatus(sub.getStatus());
            subVO.setTotalAmount(sub.getTotalAmount());
            subVO.setShippingFee(sub.getShippingFee());
            subVO.setPayAmount(sub.getPayAmount());
            subVO.setLogisticsCompany(sub.getLogisticsCompany());
            subVO.setLogisticsNo(sub.getLogisticsNo());
            subVO.setShipTime(sub.getShipTime());
            subVO.setReceiveTime(sub.getReceiveTime());

            List<OrderItem> items = itemsBySub.getOrDefault(sub.getId(), List.of());
            List<OrderItemVO> itemVOs = new ArrayList<>();
            for (OrderItem item : items) {
                OrderItemVO itemVO = new OrderItemVO();
                itemVO.setId(item.getId());
                itemVO.setProductId(item.getProductId());
                itemVO.setSkuId(item.getSkuId());
                itemVO.setProductName(item.getProductName());
                itemVO.setSkuSpec(item.getSkuSpec());
                itemVO.setProductImage(item.getProductImage());
                itemVO.setPrice(item.getPrice());
                itemVO.setQuantity(item.getQuantity());
                itemVO.setTotalAmount(item.getTotalAmount());
                itemVOs.add(itemVO);
            }
            subVO.setItems(itemVOs);
            subVOs.add(subVO);
        }
        vo.setSubs(subVOs);
        return vo;
    }

    private String joinAddress(OrderMain order) {
        StringBuilder sb = new StringBuilder();
        append(sb, order.getReceiverProvince());
        append(sb, order.getReceiverCity());
        append(sb, order.getReceiverDistrict());
        append(sb, order.getReceiverDetail());
        return sb.toString();
    }

    private void append(StringBuilder sb, String value) {
        if (StringUtils.hasText(value)) {
            sb.append(value);
        }
    }

    private Map<Long, BigDecimal> allocateDiscount(Map<Long, BigDecimal> storeTotals, BigDecimal discount,
                                                   CouponService.CouponUseResult couponUse) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        if (storeTotals.isEmpty()) {
            return result;
        }
        if (discount == null || discount.compareTo(BigDecimal.ZERO) <= 0) {
            storeTotals.keySet().forEach(storeId -> result.put(storeId, BigDecimal.ZERO));
            return result;
        }
        if (couponUse != null && "STORE".equalsIgnoreCase(couponUse.coupon().getScope())) {
            Long storeId = couponUse.coupon().getStoreId();
            BigDecimal storeTotal = storeTotals.getOrDefault(storeId, BigDecimal.ZERO);
            result.put(storeId, discount.min(storeTotal).max(BigDecimal.ZERO));
            return result;
        }
        BigDecimal total = storeTotals.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal allocated = BigDecimal.ZERO;
        int index = 0;
        for (Map.Entry<Long, BigDecimal> entry : storeTotals.entrySet()) {
            index++;
            BigDecimal share;
            if (index == storeTotals.size()) {
                share = discount.subtract(allocated);
            } else if (total.compareTo(BigDecimal.ZERO) > 0) {
                share = discount.multiply(entry.getValue())
                        .divide(total, 2, RoundingMode.HALF_UP);
                allocated = allocated.add(share);
            } else {
                share = BigDecimal.ZERO;
            }
            result.put(entry.getKey(), share.min(entry.getValue()).max(BigDecimal.ZERO));
        }
        return result;
    }

    private String generateNo(String prefix) {
        return prefix + NO_FORMATTER.format(LocalDateTime.now())
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
    }

    private record CheckoutLine(CartItem cartItem, Product product, ProductSku sku,
                                Store store, int quantity, BigDecimal price) {
    }
}
