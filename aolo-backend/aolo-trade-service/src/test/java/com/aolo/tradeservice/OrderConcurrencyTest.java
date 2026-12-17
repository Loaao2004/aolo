package com.aolo.tradeservice;

import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.aftersale.constant.AfterSaleStatus;
import com.aolo.trade.aftersale.entity.AfterSale;
import com.aolo.trade.aftersale.entity.AfterSaleItem;
import com.aolo.trade.aftersale.mapper.AfterSaleItemMapper;
import com.aolo.trade.aftersale.mapper.AfterSaleMapper;
import com.aolo.trade.aftersale.service.AfterSaleService;
import com.aolo.trade.aftersale.vo.AfterSaleListVO;
import com.aolo.trade.cart.entity.CartItem;
import com.aolo.trade.cart.mapper.CartItemMapper;
import com.aolo.trade.commission.entity.CommissionRecord;
import com.aolo.trade.commission.mapper.CommissionRecordMapper;
import com.aolo.trade.commission.service.CommissionService;
import com.aolo.trade.order.dto.OrderCreateDTO;
import com.aolo.trade.order.dto.OrderShipDTO;
import com.aolo.trade.order.entity.OrderItem;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.entity.StockReservation;
import com.aolo.trade.order.mapper.OrderItemMapper;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.aolo.trade.order.mapper.StockReservationMapper;
import com.aolo.trade.order.service.MerchantOrderService;
import com.aolo.trade.order.service.OrderService;
import com.aolo.trade.order.service.PlatformOrderService;
import com.aolo.trade.order.vo.MerchantOrderVO;
import com.aolo.trade.order.vo.OrderCreateVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 订单并发场景集成测试（Phase 3.5 随交易域迁入 aolo-trade-service；Phase 3.6 数据层收口后交易数据源为独立 schema aolo_trade）。
 *
 * 依赖本地 dev 数据库（application-dev.yml，指向 aolo_trade）与本地运行中的 account-service（8084，AOLO_ACCOUNT_SERVICE_BASE_URL）、
 * product-service（8085，AOLO_PRODUCT_SERVICE_BASE_URL）：Phase 3.3/3.4 起商家/地址/店铺/权限与商品/规格/库存原子操作
 * 均经内部 API 跨服务调用；业务夹具跨 schema 写入 aolo_account / aolo_product，每个用例结束后物理删除，不依赖、也不污染已有业务数据。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("dev")
class OrderConcurrencyTest {

    private static final long WAIT_SECONDS = 20;

    @Autowired
    private OrderService orderService;

    @Autowired
    private PlatformOrderService platformOrderService;

    @Autowired
    private CommissionService commissionService;

    @Autowired
    private MerchantOrderService merchantOrderService;

    @Autowired
    private AfterSaleService afterSaleService;

    @Autowired
    private AfterSaleMapper afterSaleMapper;

    @Autowired
    private AfterSaleItemMapper afterSaleItemMapper;

    @Autowired
    private CartItemMapper cartItemMapper;

    @Autowired
    private OrderMainMapper orderMainMapper;

    @Autowired
    private OrderSubMapper orderSubMapper;

    @Autowired
    private OrderItemMapper orderItemMapper;

    @Autowired
    private StockReservationMapper stockReservationMapper;

    @Autowired
    private CommissionRecordMapper commissionRecordMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> memberIds = new ArrayList<>();
    private final List<Long> merchantIds = new ArrayList<>();
    private final List<Long> storeIds = new ArrayList<>();
    private final List<Long> productIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        memberIds.clear();
        merchantIds.clear();
        storeIds.clear();
        productIds.clear();
    }

    @AfterEach
    void cleanUp() {
        // 按依赖顺序物理删除，避免逻辑删除残留数据
        List<Long> mainIds = selectIds("SELECT id FROM order_main WHERE member_id IN (%s)", memberIds);
        List<Long> subIds = selectIds("SELECT id FROM order_sub WHERE main_order_id IN (%s)", mainIds);
        List<Long> afterSaleIds = selectIds("SELECT id FROM after_sale WHERE sub_order_id IN (%s)", subIds);
        List<Long> merchantUserIds = selectIds("SELECT id FROM aolo_account.merchant_user WHERE merchant_id IN (%s)", merchantIds);

        deleteIn("refund_record", "after_sale_id", afterSaleIds);
        deleteIn("after_sale_log", "after_sale_id", afterSaleIds);
        deleteIn("after_sale_item", "after_sale_id", afterSaleIds);
        deleteIn("after_sale", "id", afterSaleIds);
        deleteIn("aolo_account.merchant_user", "id", merchantUserIds);
        deleteIn("commission_record", "order_sub_id", subIds);
        deleteIn("stock_reservation", "main_order_id", mainIds);
        deleteIn("order_item", "main_order_id", mainIds);
        deleteIn("payment", "main_order_id", mainIds);
        deleteIn("order_sub", "main_order_id", mainIds);
        deleteIn("order_main", "id", mainIds);
        deleteIn("cart_item", "member_id", memberIds);
        deleteIn("aolo_product.product_sku", "product_id", productIds);
        deleteIn("aolo_product.product", "id", productIds);
        deleteIn("aolo_account.store", "id", storeIds);
        deleteIn("aolo_account.merchant", "id", merchantIds);
        deleteIn("aolo_account.member_address", "member_id", memberIds);
        deleteIn("aolo_account.member", "id", memberIds);
    }

    @Test
    void concurrentCheckoutWithDifferentRequestIdsCreatesSingleOrder() throws Exception {
        Fixture fixture = createCheckoutFixture(10, 1);
        OrderCreateDTO first = checkoutRequest(fixture.addressId());
        OrderCreateDTO second = checkoutRequest(fixture.addressId());

        List<Object> results = runConcurrently(
                () -> orderService.create(fixture.memberId(), first),
                () -> orderService.create(fixture.memberId(), second));

        assertThat(results).allMatch(result -> result instanceof OrderCreateVO || result instanceof BizException);
        assertThat(results.stream().filter(OrderCreateVO.class::isInstance)).hasSize(1);
        List<BizException> failures = results.stream()
                .filter(BizException.class::isInstance)
                .map(BizException.class::cast)
                .toList();
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).getMessage()).contains("请选择要结算的商品");

        Integer orderCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM order_main WHERE member_id = ?", Integer.class, fixture.memberId());
        assertThat(orderCount).isEqualTo(1);

        assertThat(stockOf(fixture.skuId())).isEqualTo(10);
        assertThat(lockedStockOf(fixture.skuId())).isEqualTo(1);
    }

    @Test
    void concurrentConfirmReceiptCompletesMainOrder() throws Exception {
        Long memberId = createMember();
        OrderMain main = createPaidOrder(memberId);
        OrderSub first = createSubOrder(main.getId(), "SHIPPED");
        OrderSub second = createSubOrder(main.getId(), "SHIPPED");

        List<Object> results = runConcurrently(
                () -> {
                    orderService.confirmReceipt(memberId, main.getOrderNo(), first.getSubOrderNo());
                    return "ok";
                },
                () -> {
                    orderService.confirmReceipt(memberId, main.getOrderNo(), second.getSubOrderNo());
                    return "ok";
                });

        assertThat(results).containsOnly("ok");
        assertThat(orderMainMapper.selectById(main.getId()).getStatus()).isEqualTo("COMPLETED");
        assertThat(orderSubMapper.selectById(first.getId()).getStatus()).isEqualTo("COMPLETED");
        assertThat(orderSubMapper.selectById(second.getId()).getStatus()).isEqualTo("COMPLETED");
    }

    @Test
    void forceCloseAndCommissionSettleDoNotCorruptEachOther() throws Exception {
        Fixture fixture = createCheckoutFixture(8, 2);
        OrderMain main = createPaidOrder(fixture.memberId());
        OrderSub sub = createSubOrder(main.getId(), "TO_SHIP");
        OrderItem item = createOrderItem(main.getId(), sub.getId(), fixture.skuId(), 2, new BigDecimal("50.00"));
        StockReservation reservation = createReservation(main.getId(), sub.getId(), item.getId(), fixture.skuId(), 2);
        CommissionRecord commission = createCommissionRecord(sub.getId(), new BigDecimal("100.00"));

        List<Object> results = runConcurrently(
                () -> {
                    platformOrderService.closeSubOrder(main.getOrderNo(), sub.getSubOrderNo(), "测试强制关闭");
                    return "closed";
                },
                () -> {
                    int updated = commissionRecordMapper.update(null,
                            new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<CommissionRecord>()
                                    .eq(CommissionRecord::getId, commission.getId())
                                    .eq(CommissionRecord::getStatus, "PENDING")
                                    .set(CommissionRecord::getStatus, "SETTLED")
                                    .set(CommissionRecord::getSettleTime, java.time.LocalDateTime.now()));
                    if (updated == 0) {
                        throw new com.aolo.common.exception.BizException(
                                com.aolo.common.enums.ErrorCode.CONFLICT, "佣金记录已结算或状态不允许");
                    }
                    return "settled";
                });

        assertThat(results.stream().filter(String.class::isInstance)).hasSize(1);
        List<Object> failures = results.stream().filter(Exception.class::isInstance).toList();
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0)).isInstanceOf(BizException.class);

        OrderSub latestSub = orderSubMapper.selectById(sub.getId());
        CommissionRecord latestCommission = commissionRecordMapper.selectById(commission.getId());
        StockReservation latestReservation = stockReservationMapper.selectById(reservation.getId());

        if ("CANCELLED".equals(latestSub.getStatus())) {
            // 强制关闭先成功：佣金记录删除、预占释放、库存回补
            assertThat(results).contains("closed");
            assertThat(latestCommission).isNull();
            assertThat(latestReservation.getStatus()).isEqualTo("RELEASED");
            assertThat(stockOf(fixture.skuId())).isEqualTo(10);
        } else {
            // 佣金先结算：强制关闭必须失败，订单和库存保持原状
            assertThat(latestSub.getStatus()).isEqualTo("TO_SHIP");
            assertThat(results).contains("settled");
            assertThat(latestCommission).isNotNull();
            assertThat(latestCommission.getStatus()).isEqualTo("SETTLED");
            assertThat(latestReservation.getStatus()).isEqualTo("DEDUCTED");
            assertThat(stockOf(fixture.skuId())).isEqualTo(8);
        }
    }

    @Test
    void merchantShipBlockedByActiveAfterSale() {
        Long merchantId = createMerchant();
        Long storeId = createStore(merchantId);
        Long merchantUserId = createMerchantUser(merchantId);
        Long memberId = createMember();
        OrderMain main = createPaidOrder(memberId);

        OrderSub blockedSub = createSubOrder(main.getId(), "TO_SHIP", merchantId, storeId);
        OrderItem blockedItem = createOrderItem(main.getId(), blockedSub.getId(), 1L, 2, new BigDecimal("50.00"));
        AfterSale afterSale = createActiveAfterSale(main, blockedSub, blockedItem, memberId,
                merchantId, storeId);

        MerchantOrderVO detail = merchantOrderService.detail(merchantUserId, blockedSub.getSubOrderNo());
        assertThat(detail.getShippingBlocked()).isTrue();
        assertThat(detail.getAfterSaleNo()).isEqualTo(afterSale.getAfterSaleNo());
        assertThat(detail.getAfterSaleStatus()).isEqualTo(AfterSaleStatus.PENDING_MERCHANT);

        PageResult<MerchantOrderVO> orderPage = merchantOrderService.page(merchantUserId, null,
                blockedSub.getSubOrderNo(), new PageQuery());
        assertThat(orderPage.getList()).hasSize(1);
        assertThat(orderPage.getList().get(0).getShippingBlocked()).isTrue();
        assertThat(orderPage.getList().get(0).getAfterSaleNo()).isEqualTo(afterSale.getAfterSaleNo());

        PageResult<AfterSaleListVO> afterSalePage = afterSaleService.pageForMerchant(merchantUserId,
                null, null, new PageQuery());
        AfterSaleListVO row = afterSalePage.getList().stream()
                .filter(item -> afterSale.getAfterSaleNo().equals(item.getAfterSaleNo()))
                .findFirst().orElseThrow();
        assertThat(row.getItems()).hasSize(1);
        assertThat(row.getItems().get(0).getProductName()).isEqualTo("并发测试商品");
        assertThat(row.getItemCount()).isEqualTo(2);

        assertThatThrownBy(() -> merchantOrderService.ship(merchantUserId,
                blockedSub.getSubOrderNo(), shipRequest()))
                .isInstanceOf(BizException.class)
                .hasMessage("该子订单存在进行中的售后，不能发货");
        assertThat(orderSubMapper.selectById(blockedSub.getId()).getStatus()).isEqualTo("TO_SHIP");

        OrderSub normalSub = createSubOrder(main.getId(), "TO_SHIP", merchantId, storeId);
        merchantOrderService.ship(merchantUserId, normalSub.getSubOrderNo(), shipRequest());
        OrderSub shipped = orderSubMapper.selectById(normalSub.getId());
        assertThat(shipped.getStatus()).isEqualTo("SHIPPED");
        assertThat(shipped.getLogisticsNo()).isEqualTo("SF1234567890");
    }

    private List<Object> runConcurrently(Callable<?>... tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.length);
        CountDownLatch ready = new CountDownLatch(tasks.length);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<?> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("并发任务启动超时");
                    }
                    try {
                        return task.call();
                    } catch (Exception e) {
                        return e;
                    }
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Object> results = new ArrayList<>();
            for (Future<Object> future : futures) {
                results.add(future.get(WAIT_SECONDS, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private Fixture createCheckoutFixture(int stock, int quantity) {
        Long memberId = createMember();
        Long addressId = createAddress(memberId);
        Long merchantId = createMerchant();
        Long storeId = createStore(merchantId);
        Long productId = createProduct(storeId, merchantId);
        Long skuId = createSku(productId, stock);

        CartItem cartItem = new CartItem();
        cartItem.setMemberId(memberId);
        cartItem.setStoreId(storeId);
        cartItem.setProductId(productId);
        cartItem.setSkuId(skuId);
        cartItem.setQuantity(quantity);
        cartItem.setChecked(true);
        cartItemMapper.insert(cartItem);

        return new Fixture(memberId, addressId, merchantId, storeId, productId, skuId);
    }

    // Phase 3.6：交易域数据源为 aolo_trade，账户/商品域夹具用 JdbcTemplate 以跨 schema 限定名直接写入
    // aolo_account / aolo_product（root 账号具备跨 schema 权限；测试后按依赖顺序物理删除，不污染已有业务数据）

    private Long createMember() {
        Long id = insertAndReturnId(
                "INSERT INTO aolo_account.member (username, password, nickname, avatar, phone, status) VALUES (?, ?, ?, ?, ?, ?)",
                "it_" + uid(), "test", "并发测试买家", "", "13800000000", "NORMAL");
        memberIds.add(id);
        return id;
    }

    private Long createAddress(Long memberId) {
        return insertAndReturnId(
                "INSERT INTO aolo_account.member_address (member_id, receiver, phone, province, city, district, detail, is_default) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 1)",
                memberId, "并发测试", "13800000000", "上海市", "上海市", "浦东新区", "测试路 1 号");
    }

    private Long createMerchant() {
        Long id = insertAndReturnId(
                "INSERT INTO aolo_account.merchant (merchant_no, merchant_name, contact_name, contact_phone, license_no, "
                        + "license_image, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                "IT" + uid(), "并发测试商家", "测试", "13800000000", "", "", "APPROVED");
        merchantIds.add(id);
        return id;
    }

    private Long createStore(Long merchantId) {
        Long id = insertAndReturnId(
                "INSERT INTO aolo_account.store (merchant_id, store_name, logo, description, status) VALUES (?, ?, ?, ?, ?)",
                merchantId, "并发测试店铺", "", "", "OPEN");
        storeIds.add(id);
        return id;
    }

    private Long createMerchantUser(Long merchantId) {
        return insertAndReturnId(
                "INSERT INTO aolo_account.merchant_user (merchant_id, username, password, role_key, status) "
                        + "VALUES (?, ?, ?, ?, ?)",
                merchantId, "mu_" + uid(), "test", "MERCHANT_ADMIN", "NORMAL");
    }

    private Long insertAndReturnId(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("夹具写入未返回主键");
        }
        return key.longValue();
    }

    private Long createProduct(Long storeId, Long merchantId) {
        Long id = insertAndReturnId(
                "INSERT INTO aolo_product.product (store_id, merchant_id, category_id, name, subtitle, main_image, detail_html, "
                        + "min_price, max_price, audit_status, sale_status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                storeId, merchantId, 1L, "并发测试商品", "", "", "",
                new BigDecimal("50.00"), new BigDecimal("50.00"), "APPROVED", "ON_SALE");
        productIds.add(id);
        return id;
    }

    private Long createSku(Long productId, int stock) {
        return insertAndReturnId(
                "INSERT INTO aolo_product.product_sku (product_id, sku_code, spec_json, spec_text, price, stock, locked_stock, status) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                productId, "SKU" + uid(), "{}", "默认规格", new BigDecimal("50.00"), stock, 0, "NORMAL");
    }

    private Integer stockOf(Long skuId) {
        return jdbcTemplate.queryForObject("SELECT stock FROM aolo_product.product_sku WHERE id = ?", Integer.class, skuId);
    }

    private Integer lockedStockOf(Long skuId) {
        return jdbcTemplate.queryForObject("SELECT locked_stock FROM aolo_product.product_sku WHERE id = ?", Integer.class, skuId);
    }

    private OrderCreateDTO checkoutRequest(Long addressId) {
        OrderCreateDTO dto = new OrderCreateDTO();
        dto.setRequestId("REQ" + uid());
        dto.setAddressId(addressId);
        dto.setRemark("");
        return dto;
    }

    private OrderMain createPaidOrder(Long memberId) {
        OrderMain main = new OrderMain();
        main.setOrderNo("O" + uid());
        main.setRequestId("REQ" + uid());
        main.setMemberId(memberId);
        main.setTotalAmount(new BigDecimal("100.00"));
        main.setShippingFee(BigDecimal.ZERO);
        main.setPayAmount(new BigDecimal("100.00"));
        main.setStatus("PAID");
        main.setPayTime(LocalDateTime.now());
        main.setCancelReason("");
        main.setReceiverName("并发测试");
        main.setReceiverPhone("13800000000");
        main.setReceiverProvince("上海市");
        main.setReceiverCity("上海市");
        main.setReceiverDistrict("浦东新区");
        main.setReceiverDetail("测试路 1 号");
        main.setRemark("");
        orderMainMapper.insert(main);
        return main;
    }

    private OrderSub createSubOrder(Long mainOrderId, String status) {
        return createSubOrder(mainOrderId, status, 1L, 1L);
    }

    private OrderSub createSubOrder(Long mainOrderId, String status, Long merchantId, Long storeId) {
        OrderSub sub = new OrderSub();
        sub.setSubOrderNo("S" + uid());
        sub.setMainOrderId(mainOrderId);
        sub.setStoreId(storeId);
        sub.setMerchantId(merchantId);
        sub.setTotalAmount(new BigDecimal("100.00"));
        sub.setShippingFee(BigDecimal.ZERO);
        sub.setPayAmount(new BigDecimal("100.00"));
        sub.setStatus(status);
        sub.setLogisticsCompany("");
        sub.setLogisticsNo("");
        sub.setShipTime("SHIPPED".equals(status) ? LocalDateTime.now() : null);
        sub.setCancelReason("");
        orderSubMapper.insert(sub);
        return sub;
    }

    private AfterSale createActiveAfterSale(OrderMain main, OrderSub sub, OrderItem item, Long memberId,
                                            Long merchantId, Long storeId) {
        LocalDateTime now = LocalDateTime.now();
        AfterSale afterSale = new AfterSale();
        afterSale.setAfterSaleNo("AS" + uid());
        afterSale.setMainOrderId(main.getId());
        afterSale.setSubOrderId(sub.getId());
        afterSale.setOrderNo(main.getOrderNo());
        afterSale.setSubOrderNo(sub.getSubOrderNo());
        afterSale.setMemberId(memberId);
        afterSale.setMerchantId(merchantId);
        afterSale.setStoreId(storeId);
        afterSale.setType(AfterSaleStatus.TYPE_REFUND_ONLY);
        afterSale.setStatus(AfterSaleStatus.PENDING_MERCHANT);
        afterSale.setReason("测试售后");
        afterSale.setRefundAmount(new BigDecimal("100.00"));
        afterSale.setCreateTime(now);
        afterSale.setUpdateTime(now);
        afterSaleMapper.insert(afterSale);

        AfterSaleItem afterSaleItem = new AfterSaleItem();
        afterSaleItem.setAfterSaleId(afterSale.getId());
        afterSaleItem.setOrderItemId(item.getId());
        afterSaleItem.setSkuId(item.getSkuId());
        afterSaleItem.setProductName(item.getProductName());
        afterSaleItem.setSkuSpec(item.getSkuSpec());
        afterSaleItem.setProductImage(item.getProductImage());
        afterSaleItem.setPrice(item.getPrice());
        afterSaleItem.setQuantity(item.getQuantity());
        afterSaleItem.setRefundAmount(new BigDecimal("100.00"));
        afterSaleItem.setCreateTime(now);
        afterSaleItemMapper.insert(afterSaleItem);
        return afterSale;
    }

    private OrderShipDTO shipRequest() {
        OrderShipDTO dto = new OrderShipDTO();
        dto.setLogisticsCompany("顺丰");
        dto.setLogisticsNo("SF1234567890");
        return dto;
    }

    private OrderItem createOrderItem(Long mainOrderId, Long subOrderId, Long skuId, int quantity, BigDecimal price) {
        OrderItem item = new OrderItem();
        item.setOrderSubId(subOrderId);
        item.setMainOrderId(mainOrderId);
        item.setProductId(1L);
        item.setSkuId(skuId);
        item.setProductName("并发测试商品");
        item.setSkuSpec("默认规格");
        item.setProductImage("");
        item.setPrice(price);
        item.setQuantity(quantity);
        item.setTotalAmount(price.multiply(BigDecimal.valueOf(quantity)));
        orderItemMapper.insert(item);
        return item;
    }

    private StockReservation createReservation(Long mainOrderId, Long subOrderId, Long orderItemId,
                                               Long skuId, int quantity) {
        StockReservation reservation = new StockReservation();
        reservation.setReservationNo("R" + uid());
        reservation.setMainOrderId(mainOrderId);
        reservation.setSubOrderId(subOrderId);
        reservation.setOrderItemId(orderItemId);
        reservation.setSkuId(skuId);
        reservation.setQuantity(quantity);
        reservation.setStatus("DEDUCTED");
        reservation.setExpireTime(LocalDateTime.now().plusMinutes(30));
        stockReservationMapper.insert(reservation);
        return reservation;
    }

    private CommissionRecord createCommissionRecord(Long subOrderId, BigDecimal orderAmount) {
        CommissionRecord record = new CommissionRecord();
        record.setOrderSubId(subOrderId);
        record.setMerchantId(1L);
        record.setStoreId(1L);
        record.setOrderAmount(orderAmount);
        record.setRate(new BigDecimal("0.0500"));
        record.setCommissionAmount(new BigDecimal("5.00"));
        record.setStatus("PENDING");
        commissionRecordMapper.insert(record);
        return record;
    }

    private List<Long> selectIds(String sqlTemplate, List<Long> args) {
        if (args.isEmpty()) {
            return List.of();
        }
        String sql = String.format(sqlTemplate, placeholders(args.size()));
        return jdbcTemplate.queryForList(sql, Long.class, args.toArray());
    }

    private void deleteIn(String table, String column, List<Long> ids) {
        if (ids.isEmpty()) {
            return;
        }
        String sql = "DELETE FROM " + table + " WHERE " + column + " IN (" + placeholders(ids.size()) + ")";
        jdbcTemplate.update(sql, ids.toArray());
    }

    private String placeholders(int count) {
        return String.join(",", Collections.nCopies(count, "?"));
    }

    private String uid() {
        return String.valueOf(System.nanoTime());
    }

    private record Fixture(Long memberId, Long addressId, Long merchantId, Long storeId,
                           Long productId, Long skuId) {
    }
}
