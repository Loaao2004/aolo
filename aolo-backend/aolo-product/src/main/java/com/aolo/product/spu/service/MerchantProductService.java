package com.aolo.product.spu.service;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.mapper.MerchantUserMapper;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.product.category.entity.Category;
import com.aolo.product.category.mapper.CategoryMapper;
import com.aolo.product.spu.dto.ProductImageDTO;
import com.aolo.product.spu.dto.ProductSaveDTO;
import com.aolo.product.spu.dto.ProductSkuDTO;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.entity.ProductImage;
import com.aolo.product.spu.entity.ProductSku;
import com.aolo.product.spu.mapper.ProductImageMapper;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.product.spu.mapper.ProductSkuMapper;
import com.aolo.product.spu.vo.ProductDetailVO;
import com.aolo.product.spu.vo.ProductMerchantVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * 商家商品管理服务。
 */
@Service
public class MerchantProductService {

    private final ProductMapper productMapper;
    private final ProductSkuMapper productSkuMapper;
    private final ProductImageMapper productImageMapper;
    private final CategoryMapper categoryMapper;
    private final MerchantUserMapper merchantUserMapper;
    private final MerchantMapper merchantMapper;
    private final StoreMapper storeMapper;
    private final ProductAssembler productAssembler;
    private final ObjectMapper objectMapper;

    public MerchantProductService(ProductMapper productMapper,
                                  ProductSkuMapper productSkuMapper,
                                  ProductImageMapper productImageMapper,
                                  CategoryMapper categoryMapper,
                                  MerchantUserMapper merchantUserMapper,
                                  MerchantMapper merchantMapper,
                                  StoreMapper storeMapper,
                                  ProductAssembler productAssembler,
                                  ObjectMapper objectMapper) {
        this.productMapper = productMapper;
        this.productSkuMapper = productSkuMapper;
        this.productImageMapper = productImageMapper;
        this.categoryMapper = categoryMapper;
        this.merchantUserMapper = merchantUserMapper;
        this.merchantMapper = merchantMapper;
        this.storeMapper = storeMapper;
        this.productAssembler = productAssembler;
        this.objectMapper = objectMapper;
    }

    public PageResult<ProductMerchantVO> page(Long merchantUserId,
                                              String auditStatus,
                                              String saleStatus,
                                              String keyword,
                                              PageQuery pageQuery) {
        MerchantContext context = context(merchantUserId);
        Page<Product> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<Product>()
                .eq(Product::getMerchantId, context.user().getMerchantId());
        if (StringUtils.hasText(auditStatus)) {
            wrapper.eq(Product::getAuditStatus, auditStatus);
        }
        if (StringUtils.hasText(saleStatus)) {
            wrapper.eq(Product::getSaleStatus, saleStatus);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(Product::getName, keyword).or().like(Product::getSubtitle, keyword));
        }
        wrapper.orderByDesc(Product::getCreateTime);

        Page<Product> result = productMapper.selectPage(page, wrapper);
        List<ProductMerchantVO> list = result.getRecords().stream()
                .map(product -> productAssembler.merchantCard(product, context.store()))
                .toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    public ProductDetailVO detail(Long merchantUserId, Long productId) {
        MerchantContext context = context(merchantUserId);
        Product product = getOwnedProduct(context, productId);
        return productAssembler.detail(product);
    }

    @Transactional
    public Long create(Long merchantUserId, ProductSaveDTO dto) {
        MerchantContext context = context(merchantUserId);
        validateCategory(dto.getCategoryId());
        SkuStats stats = validateSkus(dto.getSkus());

        Product product = new Product();
        product.setStoreId(context.store().getId());
        product.setMerchantId(context.user().getMerchantId());
        product.setCategoryId(dto.getCategoryId());
        product.setName(dto.getName());
        product.setSubtitle(dto.getSubtitle() == null ? "" : dto.getSubtitle());
        product.setMainImage(resolveMainImage(dto));
        product.setDetailHtml(dto.getDetailHtml() == null ? "" : dto.getDetailHtml());
        product.setMinPrice(stats.minPrice());
        product.setMaxPrice(stats.maxPrice());
        product.setAuditStatus("DRAFT");
        product.setAuditRemark("");
        product.setSaleStatus("OFF_SHELF");
        productMapper.insert(product);

        saveImages(product.getId(), dto.getImages());
        saveSkus(product.getId(), dto.getSkus());
        return product.getId();
    }

    @Transactional
    public void update(Long merchantUserId, Long productId, ProductSaveDTO dto) {
        MerchantContext context = context(merchantUserId);
        Product product = getOwnedProduct(context, productId);
        validateCategory(dto.getCategoryId());
        SkuStats stats = validateSkus(dto.getSkus());

        List<ProductSku> oldSkus = productSkuMapper.selectList(new LambdaQueryWrapper<ProductSku>()
                .eq(ProductSku::getProductId, productId));
        String mainImage = resolveMainImage(dto);
        String subtitle = dto.getSubtitle() == null ? "" : dto.getSubtitle();
        String detailHtml = dto.getDetailHtml() == null ? "" : dto.getDetailHtml();

        boolean keyChanged = !Objects.equals(product.getName(), dto.getName())
                || !Objects.equals(product.getCategoryId(), dto.getCategoryId())
                || !Objects.equals(product.getMainImage(), mainImage)
                || !Objects.equals(product.getDetailHtml(), detailHtml)
                || !Objects.equals(skuSignatures(oldSkus), newSkuSignatures(dto.getSkus()));

        String auditStatus = product.getAuditStatus();
        String saleStatus = product.getSaleStatus();
        String auditRemark = product.getAuditRemark();
        LocalDateTime auditTime = product.getAuditTime();
        LocalDateTime onSaleTime = product.getOnSaleTime();

        if (keyChanged && "APPROVED".equals(auditStatus)) {
            auditStatus = "PENDING";
            saleStatus = "OFF_SHELF";
            auditRemark = "";
            auditTime = null;
            onSaleTime = null;
        }

        productMapper.update(null, new LambdaUpdateWrapper<Product>()
                .eq(Product::getId, productId)
                .set(Product::getCategoryId, dto.getCategoryId())
                .set(Product::getName, dto.getName())
                .set(Product::getSubtitle, subtitle)
                .set(Product::getMainImage, mainImage)
                .set(Product::getDetailHtml, detailHtml)
                .set(Product::getMinPrice, stats.minPrice())
                .set(Product::getMaxPrice, stats.maxPrice())
                .set(Product::getAuditStatus, auditStatus)
                .set(Product::getAuditRemark, auditRemark)
                .set(Product::getAuditTime, auditTime)
                .set(Product::getSaleStatus, saleStatus)
                .set(Product::getOnSaleTime, onSaleTime));

        productImageMapper.delete(new LambdaQueryWrapper<ProductImage>()
                .eq(ProductImage::getProductId, productId));
        saveImages(productId, dto.getImages());
        syncSkus(productId, dto.getSkus(), oldSkus);
    }

    @Transactional
    public void delete(Long merchantUserId, Long productId) {
        MerchantContext context = context(merchantUserId);
        Product product = getOwnedProduct(context, productId);
        if ("ON_SALE".equals(product.getSaleStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "商品在售中，请先下架");
        }
        productMapper.deleteById(productId);
    }

    @Transactional
    public void submitAudit(Long merchantUserId, Long productId) {
        MerchantContext context = context(merchantUserId);
        Product product = getOwnedProduct(context, productId);
        if (!"DRAFT".equals(product.getAuditStatus()) && !"REJECTED".equals(product.getAuditStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前商品状态不能提交审核");
        }
        productMapper.update(null, new LambdaUpdateWrapper<Product>()
                .eq(Product::getId, productId)
                .set(Product::getAuditStatus, "PENDING")
                .set(Product::getAuditRemark, "")
                .set(Product::getAuditTime, null));
    }

    @Transactional
    public void onSale(Long merchantUserId, Long productId) {
        MerchantContext context = context(merchantUserId);
        Product product = getOwnedProduct(context, productId);
        if (!"APPROVED".equals(product.getAuditStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "商品审核通过后才能上架");
        }
        if (!"OFF_SHELF".equals(product.getSaleStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "商品当前状态不能上架");
        }
        productMapper.update(null, new LambdaUpdateWrapper<Product>()
                .eq(Product::getId, productId)
                .set(Product::getSaleStatus, "ON_SALE")
                .set(Product::getOnSaleTime, LocalDateTime.now()));
    }

    @Transactional
    public void offShelf(Long merchantUserId, Long productId) {
        MerchantContext context = context(merchantUserId);
        Product product = getOwnedProduct(context, productId);
        if (!"ON_SALE".equals(product.getSaleStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "商品未在售");
        }
        productMapper.update(null, new LambdaUpdateWrapper<Product>()
                .eq(Product::getId, productId)
                .set(Product::getSaleStatus, "OFF_SHELF"));
    }

    private MerchantContext context(Long merchantUserId) {
        MerchantUser user = merchantUserMapper.selectById(merchantUserId);
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        if (!"NORMAL".equals(user.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "商家账号已被禁用");
        }
        Merchant merchant = merchantMapper.selectById(user.getMerchantId());
        if (merchant == null || !"APPROVED".equals(merchant.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "商家已被禁用");
        }
        Store store = storeMapper.selectOne(new LambdaQueryWrapper<Store>()
                .eq(Store::getMerchantId, user.getMerchantId())
                .last("LIMIT 1"));
        if (store == null) {
            throw new BizException(ErrorCode.STORE_NOT_CREATED);
        }
        return new MerchantContext(user, store);
    }

    private Product getOwnedProduct(MerchantContext context, Long productId) {
        Product product = productMapper.selectById(productId);
        if (product == null || !Objects.equals(product.getMerchantId(), context.user().getMerchantId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "商品不存在");
        }
        return product;
    }

    private void validateCategory(Long categoryId) {
        Category category = categoryMapper.selectById(categoryId);
        if (category == null || category.getLevel() == null || category.getLevel() != 3) {
            throw new BizException(ErrorCode.BAD_REQUEST, "商品只能绑定三级叶子分类");
        }
        if (!"NORMAL".equals(category.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "分类已禁用");
        }
    }

    private SkuStats validateSkus(List<ProductSkuDTO> skus) {
        if (skus == null || skus.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "至少需要一个 SKU");
        }
        Set<String> codes = new HashSet<>();
        BigDecimal min = null;
        BigDecimal max = null;
        for (ProductSkuDTO sku : skus) {
            if (!codes.add(sku.getSkuCode())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "SKU 编码不能重复");
            }
            if (sku.getPrice() == null || sku.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BizException(ErrorCode.BAD_REQUEST, "SKU 价格必须大于 0");
            }
            if (sku.getStock() == null || sku.getStock() < 0) {
                throw new BizException(ErrorCode.BAD_REQUEST, "SKU 库存不能小于 0");
            }
            if (min == null || sku.getPrice().compareTo(min) < 0) {
                min = sku.getPrice();
            }
            if (max == null || sku.getPrice().compareTo(max) > 0) {
                max = sku.getPrice();
            }
        }
        return new SkuStats(min, max);
    }

    private void saveImages(Long productId, List<ProductImageDTO> images) {
        if (images == null) {
            return;
        }
        for (ProductImageDTO dto : images) {
            ProductImage image = new ProductImage();
            image.setProductId(productId);
            image.setUrl(dto.getUrl());
            image.setObjectKey(dto.getObjectKey() == null ? "" : dto.getObjectKey());
            image.setStorageType(dto.getStorageType() == null ? "LOCAL" : dto.getStorageType());
            image.setSort(dto.getSort() == null ? 0 : dto.getSort());
            productImageMapper.insert(image);
        }
    }

    private void saveSkus(Long productId, List<ProductSkuDTO> skus) {
        for (ProductSkuDTO dto : skus) {
            ProductSku sku = new ProductSku();
            sku.setProductId(productId);
            sku.setSkuCode(dto.getSkuCode());
            sku.setSpecJson(toJson(dto.getSpecJson()));
            sku.setSpecText(dto.getSpecText() == null ? "" : dto.getSpecText());
            sku.setPrice(dto.getPrice());
            sku.setStock(dto.getStock());
            sku.setLockedStock(0);
            sku.setStatus("NORMAL");
            productSkuMapper.insert(sku);
        }
    }

    private String resolveMainImage(ProductSaveDTO dto) {
        if (StringUtils.hasText(dto.getMainImage())) {
            return dto.getMainImage();
        }
        if (dto.getImages() != null && !dto.getImages().isEmpty()) {
            return dto.getImages().get(0).getUrl();
        }
        return "";
    }

    private String toJson(Object value) {
        if (value == null) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }

    private void syncSkus(Long productId, List<ProductSkuDTO> skus, List<ProductSku> existing) {
        Map<Long, ProductSku> byId = new HashMap<>();
        Map<String, ProductSku> byCode = new HashMap<>();
        for (ProductSku sku : existing) {
            byId.put(sku.getId(), sku);
            if (sku.getSkuCode() != null) {
                byCode.put(sku.getSkuCode(), sku);
            }
        }

        Set<Long> targetIds = new HashSet<>();
        for (ProductSkuDTO dto : skus) {
            ProductSku target = resolveSkuTarget(dto, byId, byCode);
            if (target != null) {
                targetIds.add(target.getId());
            }
            ProductSku sameCode = byCode.get(dto.getSkuCode());
            if (sameCode != null && (target == null || !sameCode.getId().equals(target.getId()))) {
                throw new BizException(ErrorCode.BAD_REQUEST, "SKU 编码已被其他 SKU 使用：" + dto.getSkuCode());
            }
        }
        Set<String> reservedCodes = new HashSet<>();
        for (ProductSku sku : existing) {
            if (!targetIds.contains(sku.getId()) && sku.getSkuCode() != null) {
                reservedCodes.add(sku.getSkuCode());
            }
        }
        for (ProductSkuDTO dto : skus) {
            if (reservedCodes.contains(dto.getSkuCode())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "SKU 编码已被其他 SKU 使用：" + dto.getSkuCode());
            }
        }

        Set<Long> matchedIds = new HashSet<>();
        for (ProductSkuDTO dto : skus) {
            ProductSku target = resolveSkuTarget(dto, byId, byCode);

            if (target == null) {
                ProductSku sku = new ProductSku();
                sku.setProductId(productId);
                sku.setSkuCode(dto.getSkuCode());
                sku.setSpecJson(toJson(dto.getSpecJson()));
                sku.setSpecText(dto.getSpecText() == null ? "" : dto.getSpecText());
                sku.setPrice(dto.getPrice());
                sku.setStock(dto.getStock());
                sku.setLockedStock(0);
                sku.setStatus("NORMAL");
                productSkuMapper.insert(sku);
                continue;
            }

            if (!matchedIds.add(target.getId())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "SKU 不能重复提交");
            }

            int updated = productSkuMapper.update(null, new LambdaUpdateWrapper<ProductSku>()
                    .eq(ProductSku::getId, target.getId())
                    .le(ProductSku::getLockedStock, dto.getStock())
                    .set(ProductSku::getSkuCode, dto.getSkuCode())
                    .set(ProductSku::getSpecJson, toJson(dto.getSpecJson()))
                    .set(ProductSku::getSpecText, dto.getSpecText() == null ? "" : dto.getSpecText())
                    .set(ProductSku::getPrice, dto.getPrice())
                    .set(ProductSku::getStock, dto.getStock())
                    .set(ProductSku::getStatus, "NORMAL"));
            if (updated == 0) {
                throw new BizException(ErrorCode.CONFLICT, "SKU 库存不能低于已预占库存，请重试");
            }
        }

        for (ProductSku sku : existing) {
            if (matchedIds.contains(sku.getId()) || "DISABLED".equals(sku.getStatus())) {
                continue;
            }
            int lockedStock = sku.getLockedStock() == null ? 0 : sku.getLockedStock();
            if (lockedStock > 0) {
                throw new BizException(ErrorCode.CONFLICT, "SKU 有未支付订单预占库存，不能移除");
            }
            sku.setStatus("DISABLED");
            productSkuMapper.updateById(sku);
        }
    }

    private ProductSku resolveSkuTarget(ProductSkuDTO dto,
                                        Map<Long, ProductSku> byId,
                                        Map<String, ProductSku> byCode) {
        if (dto.getId() != null) {
            ProductSku target = byId.get(dto.getId());
            if (target == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "SKU 不属于当前商品");
            }
            return target;
        }
        return dto.getSkuCode() == null ? null : byCode.get(dto.getSkuCode());
    }

    private List<String> skuSignatures(List<ProductSku> skus) {
        List<String> result = new ArrayList<>();
        for (ProductSku sku : skus) {
            if (!"NORMAL".equals(sku.getStatus())) {
                continue;
            }
            result.add(sku.getSkuCode() + "|" + specSignature(sku.getSpecJson()) + "|"
                    + (sku.getSpecText() == null ? "" : sku.getSpecText()));
        }
        result.sort(String::compareTo);
        return result;
    }

    private List<String> newSkuSignatures(List<ProductSkuDTO> skus) {
        List<String> result = new ArrayList<>();
        for (ProductSkuDTO sku : skus) {
            result.add(sku.getSkuCode() + "|" + specSignature(sku.getSpecJson()) + "|"
                    + (sku.getSpecText() == null ? "" : sku.getSpecText()));
        }
        result.sort(String::compareTo);
        return result;
    }

    private String specSignature(String json) {
        if (json == null || json.isBlank()) {
            return "{}";
        }
        try {
            Map<String, String> map = objectMapper.readValue(json, new TypeReference<Map<String, String>>() {
            });
            return toJson(new TreeMap<>(map));
        } catch (Exception e) {
            return json.trim();
        }
    }

    private String specSignature(Map<String, String> spec) {
        Map<String, String> normalized = spec == null ? new TreeMap<>() : new TreeMap<>(spec);
        return toJson(normalized);
    }

    private record MerchantContext(MerchantUser user, Store store) {
    }

    private record SkuStats(BigDecimal minPrice, BigDecimal maxPrice) {
    }
}
