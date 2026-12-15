package com.aolo.trade.seckill.service;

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
import com.aolo.trade.common.TradeNoGenerator;
import com.aolo.trade.order.entity.OrderItem;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.entity.StockReservation;
import com.aolo.trade.order.mapper.OrderItemMapper;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.aolo.trade.order.mapper.StockReservationMapper;
import com.aolo.trade.order.vo.OrderCreateVO;
import com.aolo.trade.seckill.dto.SeckillOrderDTO;
import com.aolo.trade.seckill.entity.SeckillActivity;
import com.aolo.trade.seckill.entity.SeckillItem;
import com.aolo.trade.seckill.entity.SeckillRecord;
import com.aolo.trade.seckill.mapper.SeckillActivityMapper;
import com.aolo.trade.seckill.mapper.SeckillItemMapper;
import com.aolo.trade.seckill.mapper.SeckillRecordMapper;
import com.aolo.trade.seckill.vo.SeckillRecordVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 买家秒杀下单与秒杀记录。
 */
@Slf4j
@Service
public class SeckillOrderService {

    private static final int ORDER_EXPIRE_MINUTES = 30;

    private final SeckillActivityMapper seckillActivityMapper;
    private final SeckillItemMapper seckillItemMapper;
    private final SeckillRecordMapper seckillRecordMapper;
    private final SeckillStockService seckillStockService;
    private final MemberAddressMapper memberAddressMapper;
    private final ProductMapper productMapper;
    private final ProductSkuMapper productSkuMapper;
    private final StoreMapper storeMapper;
    private final MerchantAccessService merchantAccessService;
    private final CategoryService categoryService;
    private final OrderMainMapper orderMainMapper;
    private final OrderSubMapper orderSubMapper;
    private final OrderItemMapper orderItemMapper;
    private final StockReservationMapper stockReservationMapper;
    private final BusinessMetrics metrics;

    public SeckillOrderService(SeckillActivityMapper seckillActivityMapper,
                               SeckillItemMapper seckillItemMapper,
                               SeckillRecordMapper seckillRecordMapper,
                               SeckillStockService seckillStockService,
                               MemberAddressMapper memberAddressMapper,
                               ProductMapper productMapper,
                               ProductSkuMapper productSkuMapper,
                               StoreMapper storeMapper,
                               MerchantAccessService merchantAccessService,
                               CategoryService categoryService,
                               OrderMainMapper orderMainMapper,
                               OrderSubMapper orderSubMapper,
                               OrderItemMapper orderItemMapper,
                               StockReservationMapper stockReservationMapper,
                               BusinessMetrics metrics) {
        this.seckillActivityMapper = seckillActivityMapper;
        this.seckillItemMapper = seckillItemMapper;
        this.seckillRecordMapper = seckillRecordMapper;
        this.seckillStockService = seckillStockService;
        this.memberAddressMapper = memberAddressMapper;
        this.productMapper = productMapper;
        this.productSkuMapper = productSkuMapper;
        this.storeMapper = storeMapper;
        this.merchantAccessService = merchantAccessService;
        this.categoryService = categoryService;
        this.orderMainMapper = orderMainMapper;
        this.orderSubMapper = orderSubMapper;
        this.orderItemMapper = orderItemMapper;
        this.stockReservationMapper = stockReservationMapper;
        this.metrics = metrics;
    }

    @Transactional
    public OrderCreateVO create(Long memberId, Long itemId, SeckillOrderDTO dto) {
        try {
            OrderCreateVO result = doCreate(memberId, itemId, dto);
            metrics.seckillOrder("success");
            return result;
        } catch (BizException e) {
            String message = e.getMessage() == null ? "" : e.getMessage();
            String result = message.contains("售罄") ? "sold_out"
                    : message.contains("限购") ? "limit" : "rejected";
            metrics.seckillOrder(result);
            throw e;
        } catch (RuntimeException e) {
            metrics.seckillOrder("error");
            throw e;
        }
    }

    private OrderCreateVO doCreate(Long memberId, Long itemId, SeckillOrderDTO dto) {
        OrderMain existing = orderMainMapper.selectOne(new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getRequestId, dto.getRequestId()));
        if (existing != null) {
            return existingResult(existing, memberId);
        }

        SeckillItem item = seckillItemMapper.selectById(itemId);
        if (item == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "秒杀商品不存在");
        }
        if (!"ENABLED".equals(item.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "秒杀商品已下架");
        }
        SeckillActivity activity = seckillActivityMapper.selectById(item.getActivityId());
        if (activity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "秒杀活动不存在");
        }
        if (!"ENABLED".equals(activity.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "秒杀活动已停用");
        }
        LocalDateTime now = LocalDateTime.now();
        if (activity.getStartTime() != null && now.isBefore(activity.getStartTime())) {
            throw new BizException(ErrorCode.CONFLICT, "秒杀尚未开始");
        }
        if (activity.getEndTime() != null && !now.isBefore(activity.getEndTime())) {
            throw new BizException(ErrorCode.CONFLICT, "秒杀已结束");
        }

        int quantity = dto.getQuantity();
        int limit = item.getPerMemberLimit() == null ? 1 : item.getPerMemberLimit();
        if (quantity > limit) {
            throw new BizException(ErrorCode.CONFLICT, "超过每人限购数量");
        }

        Product product = productMapper.selectById(item.getProductId());
        ProductSku sku = productSkuMapper.selectById(item.getSkuId());
        Store store = product == null ? null : storeMapper.selectById(product.getStoreId());
        String reason = invalidReason(product, sku, store, quantity);
        if (reason != null) {
            throw new BizException(ErrorCode.CONFLICT, reason);
        }

        MemberAddress address = resolveAddress(memberId, dto.getAddressId());

        int bought = seckillRecordMapper.sumValidQuantity(item.getId(), memberId);
        if (bought + quantity > limit) {
            throw new BizException(ErrorCode.CONFLICT, "超过每人限购数量");
        }

        SeckillStockService.DeductResult deductResult =
                seckillStockService.tryDeduct(item, activity, memberId, quantity);
        if (deductResult == SeckillStockService.DeductResult.LIMIT_EXCEEDED) {
            throw new BizException(ErrorCode.CONFLICT, "超过每人限购数量");
        }
        if (deductResult == SeckillStockService.DeductResult.STOCK_EMPTY) {
            throw new BizException(ErrorCode.CONFLICT, "秒杀商品已售罄");
        }
        boolean deducted = deductResult == SeckillStockService.DeductResult.OK;

        try {
            int sold = seckillItemMapper.increaseSold(item.getId(), quantity);
            if (sold == 0) {
                throw new BizException(ErrorCode.CONFLICT, "秒杀商品已售罄");
            }
            int locked = productSkuMapper.lockStock(sku.getId(), quantity);
            if (locked == 0) {
                throw new BizException(ErrorCode.CONFLICT, "商品库存不足");
            }

            BigDecimal unitPrice = item.getSeckillPrice();
            BigDecimal totalAmount = unitPrice.multiply(BigDecimal.valueOf(quantity));
            LocalDateTime expireTime = now.plusMinutes(ORDER_EXPIRE_MINUTES);

            OrderMain order = new OrderMain();
            order.setOrderNo(TradeNoGenerator.generate("O"));
            order.setRequestId(dto.getRequestId());
            order.setMemberId(memberId);
            order.setTotalAmount(totalAmount);
            order.setShippingFee(BigDecimal.ZERO);
            order.setPayAmount(totalAmount);
            order.setDiscountAmount(BigDecimal.ZERO);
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
                if (deducted) {
                    seckillStockService.restore(item.getId(), memberId, quantity);
                    deducted = false;
                }
                OrderMain concurrent = orderMainMapper.selectOne(new LambdaQueryWrapper<OrderMain>()
                        .eq(OrderMain::getRequestId, dto.getRequestId()));
                if (concurrent != null) {
                    return existingResult(concurrent, memberId);
                }
                throw new BizException(ErrorCode.CONFLICT, "请求正在处理中，请稍后重试");
            }

            OrderSub sub = new OrderSub();
            sub.setSubOrderNo(TradeNoGenerator.generate("S"));
            sub.setMainOrderId(order.getId());
            sub.setStoreId(store.getId());
            sub.setMerchantId(store.getMerchantId());
            sub.setTotalAmount(totalAmount);
            sub.setShippingFee(BigDecimal.ZERO);
            sub.setPayAmount(totalAmount);
            sub.setStatus("UNPAID");
            sub.setLogisticsCompany("");
            sub.setLogisticsNo("");
            sub.setCancelReason("");
            orderSubMapper.insert(sub);

            OrderItem orderItem = new OrderItem();
            orderItem.setOrderSubId(sub.getId());
            orderItem.setMainOrderId(order.getId());
            orderItem.setProductId(product.getId());
            orderItem.setSkuId(sku.getId());
            orderItem.setProductName(product.getName());
            orderItem.setSkuSpec(sku.getSpecText() == null ? "" : sku.getSpecText());
            orderItem.setProductImage(product.getMainImage() == null ? "" : product.getMainImage());
            orderItem.setPrice(unitPrice);
            orderItem.setQuantity(quantity);
            orderItem.setTotalAmount(totalAmount);
            orderItemMapper.insert(orderItem);

            StockReservation reservation = new StockReservation();
            reservation.setReservationNo(TradeNoGenerator.generate("R"));
            reservation.setMainOrderId(order.getId());
            reservation.setSubOrderId(sub.getId());
            reservation.setOrderItemId(orderItem.getId());
            reservation.setSkuId(sku.getId());
            reservation.setQuantity(quantity);
            reservation.setStatus("LOCKED");
            reservation.setExpireTime(expireTime);
            stockReservationMapper.insert(reservation);

            SeckillRecord record = new SeckillRecord();
            record.setActivityId(activity.getId());
            record.setItemId(item.getId());
            record.setMemberId(memberId);
            record.setOrderNo(order.getOrderNo());
            record.setRequestId(dto.getRequestId());
            record.setQuantity(quantity);
            record.setUnitPrice(unitPrice);
            record.setTotalAmount(totalAmount);
            record.setStatus("VALID");
            seckillRecordMapper.insert(record);

            return new OrderCreateVO(order.getOrderNo(), totalAmount, expireTime);
        } catch (RuntimeException e) {
            if (deducted) {
                seckillStockService.restore(item.getId(), memberId, quantity);
            }
            throw e;
        }
    }

    public PageResult<SeckillRecordVO> pageRecords(Long memberId, PageQuery pageQuery) {
        Page<SeckillRecord> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        Page<SeckillRecord> result = seckillRecordMapper.selectPage(page,
                new LambdaQueryWrapper<SeckillRecord>()
                        .eq(SeckillRecord::getMemberId, memberId)
                        .orderByDesc(SeckillRecord::getCreateTime)
                        .orderByDesc(SeckillRecord::getId));
        List<SeckillRecord> records = result.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), List.of());
        }

        Set<Long> activityIds = records.stream().map(SeckillRecord::getActivityId).collect(Collectors.toSet());
        Set<Long> itemIds = records.stream().map(SeckillRecord::getItemId).collect(Collectors.toSet());
        Set<String> orderNos = records.stream().map(SeckillRecord::getOrderNo).collect(Collectors.toSet());

        Map<Long, SeckillActivity> activityMap = seckillActivityMapper.selectBatchIds(activityIds).stream()
                .collect(Collectors.toMap(SeckillActivity::getId, Function.identity()));
        Map<Long, SeckillItem> itemMap = seckillItemMapper.selectBatchIds(itemIds).stream()
                .collect(Collectors.toMap(SeckillItem::getId, Function.identity()));
        Set<Long> productIds = itemMap.values().stream().map(SeckillItem::getProductId).collect(Collectors.toSet());
        Set<Long> skuIds = itemMap.values().stream().map(SeckillItem::getSkuId).collect(Collectors.toSet());
        Map<Long, Product> productMap = productIds.isEmpty() ? Map.of()
                : productMapper.selectBatchIds(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        Map<Long, ProductSku> skuMap = skuIds.isEmpty() ? Map.of()
                : productSkuMapper.selectBatchIds(skuIds).stream()
                .collect(Collectors.toMap(ProductSku::getId, Function.identity()));
        Map<String, String> orderStatusMap = orderMainMapper.selectList(new LambdaQueryWrapper<OrderMain>()
                        .in(OrderMain::getOrderNo, orderNos)).stream()
                .collect(Collectors.toMap(OrderMain::getOrderNo, OrderMain::getStatus));

        List<SeckillRecordVO> list = records.stream().map(record -> {
            SeckillRecordVO vo = new SeckillRecordVO();
            vo.setId(record.getId());
            vo.setActivityId(record.getActivityId());
            SeckillActivity activity = activityMap.get(record.getActivityId());
            vo.setActivityName(activity == null ? null : activity.getName());
            vo.setItemId(record.getItemId());
            vo.setOrderNo(record.getOrderNo());
            SeckillItem item = itemMap.get(record.getItemId());
            if (item != null) {
                vo.setProductId(item.getProductId());
                vo.setSkuId(item.getSkuId());
                Product product = productMap.get(item.getProductId());
                ProductSku sku = skuMap.get(item.getSkuId());
                vo.setProductName(product == null ? null : product.getName());
                vo.setProductImage(product == null ? null : product.getMainImage());
                vo.setSkuSpec(sku == null ? null : sku.getSpecText());
            }
            vo.setQuantity(record.getQuantity());
            vo.setUnitPrice(record.getUnitPrice());
            vo.setTotalAmount(record.getTotalAmount());
            vo.setStatus(record.getStatus());
            vo.setOrderStatus(orderStatusMap.get(record.getOrderNo()));
            vo.setCreateTime(record.getCreateTime());
            return vo;
        }).toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    private OrderCreateVO existingResult(OrderMain order, Long memberId) {
        if (!memberId.equals(order.getMemberId())) {
            throw new BizException(ErrorCode.CONFLICT, "requestId 已被使用");
        }
        LocalDateTime expireTime = order.getCreateTime() == null
                ? null : order.getCreateTime().plusMinutes(ORDER_EXPIRE_MINUTES);
        return new OrderCreateVO(order.getOrderNo(), order.getPayAmount(), expireTime);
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
        int stock = sku.getStock() == null ? 0 : sku.getStock();
        int locked = sku.getLockedStock() == null ? 0 : sku.getLockedStock();
        if (Math.max(0, stock - locked) < quantity) {
            return "库存不足";
        }
        return null;
    }
}
