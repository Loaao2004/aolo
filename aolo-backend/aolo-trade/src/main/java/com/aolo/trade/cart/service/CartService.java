package com.aolo.trade.cart.service;

import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.account.member.service.MemberAddressService;
import com.aolo.account.member.vo.AddressVO;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.product.category.service.CategoryService;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.entity.ProductSku;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.product.spu.mapper.ProductSkuMapper;
import com.aolo.trade.cart.dto.CartAddDTO;
import com.aolo.trade.cart.dto.CartUpdateDTO;
import com.aolo.trade.cart.entity.CartItem;
import com.aolo.trade.cart.mapper.CartItemMapper;
import com.aolo.trade.cart.vo.CartCountVO;
import com.aolo.trade.cart.vo.CartItemVO;
import com.aolo.trade.cart.vo.CartStoreGroupVO;
import com.aolo.trade.cart.vo.CartVO;
import com.aolo.trade.cart.vo.CheckoutPreviewVO;
import com.aolo.trade.cart.vo.CheckoutStoreGroupVO;
import com.aolo.trade.coupon.service.CouponService;
import com.aolo.trade.order.service.FreightCalculator;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 买家购物车服务。
 */
@Service
public class CartService {

    private static final int MAX_CART_ITEM_COUNT = 100;
    private static final int MAX_SKU_QUANTITY = 99;

    private final CartItemMapper cartItemMapper;
    private final ProductMapper productMapper;
    private final ProductSkuMapper productSkuMapper;
    private final StoreMapper storeMapper;
    private final MemberAddressService memberAddressService;
    private final MerchantAccessService merchantAccessService;
    private final CategoryService categoryService;
    private final CouponService couponService;
    private final ObjectMapper objectMapper;

    public CartService(CartItemMapper cartItemMapper,
                       ProductMapper productMapper,
                       ProductSkuMapper productSkuMapper,
                       StoreMapper storeMapper,
                       MemberAddressService memberAddressService,
                       MerchantAccessService merchantAccessService,
                       CategoryService categoryService,
                       CouponService couponService,
                       ObjectMapper objectMapper) {
        this.cartItemMapper = cartItemMapper;
        this.productMapper = productMapper;
        this.productSkuMapper = productSkuMapper;
        this.storeMapper = storeMapper;
        this.memberAddressService = memberAddressService;
        this.merchantAccessService = merchantAccessService;
        this.categoryService = categoryService;
        this.couponService = couponService;
        this.objectMapper = objectMapper;
    }

    public CartVO getCart(Long memberId) {
        List<CartItem> items = cartItemMapper.selectList(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getMemberId, memberId)
                .orderByDesc(CartItem::getUpdateTime));
        CartVO cart = new CartVO();
        cart.setStores(new ArrayList<>());
        if (items.isEmpty()) {
            return cart;
        }

        Map<Long, CartStoreGroupVO> groupMap = new LinkedHashMap<>();
        int totalQuantity = 0;
        int checkedQuantity = 0;
        int validCount = 0;
        int validCheckedCount = 0;
        BigDecimal checkedAmount = BigDecimal.ZERO;

        for (CartItem item : items) {
            Product product = productMapper.selectById(item.getProductId());
            ProductSku sku = productSkuMapper.selectById(item.getSkuId());
            Store store = storeMapper.selectById(item.getStoreId());
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            String invalidReason = invalidReason(product, sku, store, quantity);
            boolean invalid = invalidReason != null;
            boolean checked = Boolean.TRUE.equals(item.getChecked());
            int availableStock = availableStock(sku);
            BigDecimal price = sku == null || sku.getPrice() == null ? BigDecimal.ZERO : sku.getPrice();
            BigDecimal subtotal = price.multiply(BigDecimal.valueOf(quantity));

            CartItemVO vo = new CartItemVO();
            vo.setId(item.getId());
            vo.setStoreId(item.getStoreId());
            vo.setProductId(item.getProductId());
            vo.setSkuId(item.getSkuId());
            vo.setProductName(product == null ? "商品已失效" : product.getName());
            vo.setMainImage(product == null ? "" : product.getMainImage());
            vo.setSkuCode(sku == null ? "" : sku.getSkuCode());
            vo.setSpecJson(parseSpec(sku == null ? null : sku.getSpecJson()));
            vo.setSpecText(sku == null ? "" : sku.getSpecText());
            vo.setPrice(price);
            vo.setQuantity(quantity);
            vo.setAvailableStock(availableStock);
            vo.setSubtotal(subtotal);
            vo.setChecked(checked);
            vo.setInvalid(invalid);
            vo.setInvalidReason(invalidReason);

            CartStoreGroupVO group = groupMap.computeIfAbsent(item.getStoreId(), id -> {
                CartStoreGroupVO g = new CartStoreGroupVO();
                g.setStoreId(id);
                g.setStoreName(store == null ? "店铺已失效" : store.getStoreName());
                g.setStoreStatus(store == null ? "CLOSED" : store.getStatus());
                g.setItems(new ArrayList<>());
                return g;
            });
            group.getItems().add(vo);

            totalQuantity += quantity;
            if (!invalid) {
                validCount++;
                if (checked) {
                    validCheckedCount++;
                    checkedQuantity += quantity;
                    checkedAmount = checkedAmount.add(subtotal);
                    group.setCheckedAmount(group.getCheckedAmount().add(subtotal));
                }
            }
        }

        for (CartStoreGroupVO group : groupMap.values()) {
            long validItems = group.getItems().stream().filter(item -> !Boolean.TRUE.equals(item.getInvalid())).count();
            long checkedItems = group.getItems().stream()
                    .filter(item -> !Boolean.TRUE.equals(item.getInvalid()) && Boolean.TRUE.equals(item.getChecked()))
                    .count();
            group.setAllChecked(validItems > 0 && validItems == checkedItems);
        }

        cart.setStores(new ArrayList<>(groupMap.values()));
        cart.setItemCount(items.size());
        cart.setTotalQuantity(totalQuantity);
        cart.setCheckedQuantity(checkedQuantity);
        cart.setCheckedAmount(checkedAmount);
        cart.setAllChecked(validCount > 0 && validCount == validCheckedCount);
        return cart;
    }

    public CheckoutPreviewVO preview(Long memberId, List<Long> cartItemIds, Long memberCouponId) {
        List<Long> itemIds = cartItemIds == null
                ? List.of()
                : cartItemIds.stream().distinct().toList();
        LambdaQueryWrapper<CartItem> wrapper = new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getMemberId, memberId);
        if (!itemIds.isEmpty()) {
            wrapper.in(CartItem::getId, itemIds);
        } else {
            wrapper.eq(CartItem::getChecked, true);
        }
        List<CartItem> items = cartItemMapper.selectList(wrapper);
        if (items.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择要结算的商品");
        }
        if (!itemIds.isEmpty() && items.size() != itemIds.size()) {
            throw new BizException(ErrorCode.NOT_FOUND, "部分购物车项不存在");
        }

        Map<Long, CheckoutStoreGroupVO> groupMap = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        for (CartItem item : items) {
            Product product = productMapper.selectById(item.getProductId());
            ProductSku sku = productSkuMapper.selectById(item.getSkuId());
            Store store = storeMapper.selectById(item.getStoreId());
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            String reason = invalidReason(product, sku, store, quantity);
            if (reason != null) {
                throw new BizException(ErrorCode.CONFLICT, reason);
            }

            BigDecimal price = sku.getPrice() == null ? BigDecimal.ZERO : sku.getPrice();
            BigDecimal subtotal = price.multiply(BigDecimal.valueOf(quantity));
            CartItemVO itemVO = new CartItemVO();
            itemVO.setId(item.getId());
            itemVO.setStoreId(item.getStoreId());
            itemVO.setProductId(item.getProductId());
            itemVO.setSkuId(item.getSkuId());
            itemVO.setProductName(product.getName());
            itemVO.setMainImage(product.getMainImage());
            itemVO.setSkuCode(sku.getSkuCode());
            itemVO.setSpecJson(parseSpec(sku.getSpecJson()));
            itemVO.setSpecText(sku.getSpecText());
            itemVO.setPrice(price);
            itemVO.setQuantity(quantity);
            itemVO.setAvailableStock(availableStock(sku));
            itemVO.setSubtotal(subtotal);
            itemVO.setChecked(true);
            itemVO.setInvalid(false);
            itemVO.setInvalidReason(null);

            CheckoutStoreGroupVO group = groupMap.computeIfAbsent(item.getStoreId(), id -> {
                CheckoutStoreGroupVO g = new CheckoutStoreGroupVO();
                g.setStoreId(id);
                g.setStoreName(store.getStoreName());
                return g;
            });
            group.getItems().add(itemVO);
            group.setTotalAmount(group.getTotalAmount().add(subtotal));
            total = total.add(subtotal);
        }

        BigDecimal shippingTotal = BigDecimal.ZERO;
        for (CheckoutStoreGroupVO group : groupMap.values()) {
            Store store = storeMapper.selectById(group.getStoreId());
            BigDecimal shipping = FreightCalculator.calculate(store, group.getTotalAmount());
            group.setShippingFee(shipping);
            group.setPayAmount(group.getTotalAmount().add(shipping));
            shippingTotal = shippingTotal.add(shipping);
        }

        List<AddressVO> addresses = memberAddressService.list(memberId);
        Long defaultAddressId = addresses.stream()
                .filter(address -> Boolean.TRUE.equals(address.getIsDefault()))
                .map(AddressVO::getId)
                .findFirst()
                .orElse(null);

        CheckoutPreviewVO preview = new CheckoutPreviewVO();
        preview.setGroups(new ArrayList<>(groupMap.values()));
        preview.setTotalAmount(total);
        preview.setShippingFee(shippingTotal);
        BigDecimal discount = BigDecimal.ZERO;
        String couponName = null;
        if (memberCouponId != null) {
            Map<Long, BigDecimal> storeTotals = new LinkedHashMap<>();
            for (CheckoutStoreGroupVO group : groupMap.values()) {
                storeTotals.put(group.getStoreId(), group.getTotalAmount());
            }
            CouponService.CouponPreview couponPreview = couponService.preview(
                    memberId, memberCouponId, total, storeTotals);
            discount = couponPreview.discountAmount();
            couponName = couponPreview.couponName();
        }
        preview.setDiscountAmount(discount);
        preview.setPayAmount(total.add(shippingTotal).subtract(discount));
        preview.setMemberCouponId(memberCouponId);
        preview.setCouponName(couponName);
        preview.setDefaultAddressId(defaultAddressId);
        preview.setAddresses(addresses);
        return preview;
    }

    @Transactional
    public Long add(Long memberId, CartAddDTO dto) {
        ProductSku sku = productSkuMapper.selectById(dto.getSkuId());
        if (sku == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "SKU 不存在");
        }
        Product product = productMapper.selectById(sku.getProductId());
        Store store = product == null ? null : storeMapper.selectById(product.getStoreId());
        String reason = invalidReason(product, sku, store, dto.getQuantity());
        if (reason != null) {
            throw new BizException(ErrorCode.CONFLICT, reason);
        }

        CartItem existing = cartItemMapper.selectOne(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getMemberId, memberId)
                .eq(CartItem::getSkuId, dto.getSkuId()));
        if (existing != null) {
            int newQuantity = (existing.getQuantity() == null ? 0 : existing.getQuantity()) + dto.getQuantity();
            if (newQuantity > MAX_SKU_QUANTITY) {
                throw new BizException(ErrorCode.BAD_REQUEST, "单个 SKU 数量不能超过 99");
            }
            String newReason = invalidReason(product, sku, store, newQuantity);
            if (newReason != null) {
                throw new BizException(ErrorCode.CONFLICT, newReason);
            }
            existing.setStoreId(product.getStoreId());
            existing.setProductId(product.getId());
            existing.setQuantity(newQuantity);
            existing.setChecked(true);
            cartItemMapper.updateById(existing);
            return existing.getId();
        }

        Long itemCount = cartItemMapper.selectCount(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getMemberId, memberId));
        if (itemCount != null && itemCount >= MAX_CART_ITEM_COUNT) {
            throw new BizException(ErrorCode.CONFLICT, "购物车最多保存 100 种商品");
        }

        CartItem item = new CartItem();
        item.setMemberId(memberId);
        item.setStoreId(product.getStoreId());
        item.setProductId(product.getId());
        item.setSkuId(sku.getId());
        item.setQuantity(dto.getQuantity());
        item.setChecked(true);
        cartItemMapper.insert(item);
        return item.getId();
    }

    @Transactional
    public void updateItem(Long memberId, Long itemId, CartUpdateDTO dto) {
        CartItem item = getOwnedItem(memberId, itemId);
        if (dto.getQuantity() == null && dto.getChecked() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "数量和勾选状态至少传一个");
        }

        int quantity = dto.getQuantity() == null
                ? (item.getQuantity() == null ? 0 : item.getQuantity())
                : dto.getQuantity();
        if (dto.getQuantity() != null || Boolean.TRUE.equals(dto.getChecked())) {
            Product product = productMapper.selectById(item.getProductId());
            ProductSku sku = productSkuMapper.selectById(item.getSkuId());
            Store store = storeMapper.selectById(item.getStoreId());
            String reason = invalidReason(product, sku, store, quantity);
            if (reason != null) {
                throw new BizException(ErrorCode.CONFLICT, reason);
            }
        }

        cartItemMapper.update(null, new LambdaUpdateWrapper<CartItem>()
                .eq(CartItem::getId, itemId)
                .eq(CartItem::getMemberId, memberId)
                .set(dto.getQuantity() != null, CartItem::getQuantity, dto.getQuantity())
                .set(dto.getChecked() != null, CartItem::getChecked, dto.getChecked()));
    }

    @Transactional
    public void delete(Long memberId, Long itemId) {
        getOwnedItem(memberId, itemId);
        cartItemMapper.deleteById(itemId);
    }

    @Transactional
    public void checkItem(Long memberId, Long itemId, Boolean checked) {
        CartItem item = getOwnedItem(memberId, itemId);
        if (Boolean.TRUE.equals(checked)) {
            Product product = productMapper.selectById(item.getProductId());
            ProductSku sku = productSkuMapper.selectById(item.getSkuId());
            Store store = storeMapper.selectById(item.getStoreId());
            String reason = invalidReason(product, sku, store, item.getQuantity() == null ? 0 : item.getQuantity());
            if (reason != null) {
                throw new BizException(ErrorCode.CONFLICT, reason);
            }
        }

        CartItem update = new CartItem();
        update.setId(itemId);
        update.setChecked(checked);
        cartItemMapper.updateById(update);
    }

    @Transactional
    public void checkAll(Long memberId, Boolean checked, Long storeId) {
        List<CartItem> items = cartItemMapper.selectList(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getMemberId, memberId)
                .eq(storeId != null, CartItem::getStoreId, storeId));
        if (!Boolean.TRUE.equals(checked)) {
            cartItemMapper.update(null, new LambdaUpdateWrapper<CartItem>()
                    .eq(CartItem::getMemberId, memberId)
                    .eq(storeId != null, CartItem::getStoreId, storeId)
                    .set(CartItem::getChecked, false));
            return;
        }

        List<Long> validIds = new ArrayList<>();
        for (CartItem item : items) {
            Product product = productMapper.selectById(item.getProductId());
            ProductSku sku = productSkuMapper.selectById(item.getSkuId());
            Store store = storeMapper.selectById(item.getStoreId());
            if (invalidReason(product, sku, store, item.getQuantity() == null ? 0 : item.getQuantity()) == null) {
                validIds.add(item.getId());
            }
        }
        if (!validIds.isEmpty()) {
            cartItemMapper.update(null, new LambdaUpdateWrapper<CartItem>()
                    .eq(CartItem::getMemberId, memberId)
                    .in(CartItem::getId, validIds)
                    .set(CartItem::getChecked, true));
        }
    }

    @Transactional
    public void deleteInvalid(Long memberId) {
        List<CartItem> items = cartItemMapper.selectList(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getMemberId, memberId));
        List<Long> invalidIds = new ArrayList<>();
        for (CartItem item : items) {
            Product product = productMapper.selectById(item.getProductId());
            ProductSku sku = productSkuMapper.selectById(item.getSkuId());
            Store store = storeMapper.selectById(item.getStoreId());
            if (invalidReason(product, sku, store, item.getQuantity() == null ? 0 : item.getQuantity()) != null) {
                invalidIds.add(item.getId());
            }
        }
        if (!invalidIds.isEmpty()) {
            cartItemMapper.deleteBatchIds(invalidIds);
        }
    }

    public CartCountVO count(Long memberId) {
        List<CartItem> items = cartItemMapper.selectList(new LambdaQueryWrapper<CartItem>()
                .eq(CartItem::getMemberId, memberId));
        int totalQuantity = items.stream()
                .mapToInt(item -> item.getQuantity() == null ? 0 : item.getQuantity())
                .sum();
        return new CartCountVO(items.size(), totalQuantity);
    }

    private CartItem getOwnedItem(Long memberId, Long itemId) {
        CartItem item = cartItemMapper.selectById(itemId);
        if (item == null || !memberId.equals(item.getMemberId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "购物车项不存在");
        }
        return item;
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

    private Map<String, String> parseSpec(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, String>>() {
            });
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }
}
