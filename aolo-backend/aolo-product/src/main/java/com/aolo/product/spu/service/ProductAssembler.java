package com.aolo.product.spu.service;

import com.aolo.product.port.StoreQueryPort;
import com.aolo.product.port.dto.StoreInfo;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.entity.ProductImage;
import com.aolo.product.spu.entity.ProductSku;
import com.aolo.product.spu.mapper.ProductImageMapper;
import com.aolo.product.spu.mapper.ProductSkuMapper;
import com.aolo.product.spu.vo.ProductCardVO;
import com.aolo.product.spu.vo.ProductDetailVO;
import com.aolo.product.spu.vo.ProductImageVO;
import com.aolo.product.spu.vo.ProductMerchantVO;
import com.aolo.product.spu.vo.ProductSkuVO;
import com.aolo.product.spu.vo.StoreSimpleVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 商品视图组装。
 */
@Component
public class ProductAssembler {

    private final ProductImageMapper productImageMapper;
    private final ProductSkuMapper productSkuMapper;
    private final StoreQueryPort storeQueryPort;
    private final ObjectMapper objectMapper;

    public ProductAssembler(ProductImageMapper productImageMapper,
                            ProductSkuMapper productSkuMapper,
                            StoreQueryPort storeQueryPort,
                            ObjectMapper objectMapper) {
        this.productImageMapper = productImageMapper;
        this.productSkuMapper = productSkuMapper;
        this.storeQueryPort = storeQueryPort;
        this.objectMapper = objectMapper;
    }

    public ProductDetailVO detail(Product product) {
        ProductDetailVO vo = new ProductDetailVO();
        vo.setId(product.getId());
        vo.setStoreId(product.getStoreId());
        vo.setMerchantId(product.getMerchantId());
        vo.setCategoryId(product.getCategoryId());
        vo.setName(product.getName());
        vo.setSubtitle(product.getSubtitle());
        vo.setMainImage(product.getMainImage());
        vo.setDetailHtml(product.getDetailHtml());
        vo.setMinPrice(product.getMinPrice());
        vo.setMaxPrice(product.getMaxPrice());
        vo.setAuditStatus(product.getAuditStatus());
        vo.setAuditRemark(product.getAuditRemark());
        vo.setAuditTime(product.getAuditTime());
        vo.setSaleStatus(product.getSaleStatus());
        vo.setOnSaleTime(product.getOnSaleTime());
        vo.setCreateTime(product.getCreateTime());
        vo.setUpdateTime(product.getUpdateTime());
        vo.setImages(images(product.getId()));
        vo.setSkus(skus(product.getId()));
        StoreInfo store = storeQueryPort.findStore(product.getStoreId());
        vo.setStore(store == null ? null : storeSimple(store));
        return vo;
    }

    public ProductCardVO card(Product product, StoreInfo store) {
        ProductCardVO vo = new ProductCardVO();
        vo.setId(product.getId());
        vo.setName(product.getName());
        vo.setSubtitle(product.getSubtitle());
        vo.setMainImage(product.getMainImage());
        vo.setMinPrice(product.getMinPrice());
        vo.setMaxPrice(product.getMaxPrice());
        vo.setStoreId(product.getStoreId());
        vo.setStoreName(store == null ? null : store.getStoreName());
        vo.setOnSaleTime(product.getOnSaleTime());
        return vo;
    }

    public ProductMerchantVO merchantCard(Product product, StoreInfo store) {
        ProductMerchantVO vo = new ProductMerchantVO();
        vo.setId(product.getId());
        vo.setName(product.getName());
        vo.setSubtitle(product.getSubtitle());
        vo.setMainImage(product.getMainImage());
        vo.setMinPrice(product.getMinPrice());
        vo.setMaxPrice(product.getMaxPrice());
        vo.setAuditStatus(product.getAuditStatus());
        vo.setSaleStatus(product.getSaleStatus());
        vo.setCategoryId(product.getCategoryId());
        vo.setStoreId(product.getStoreId());
        vo.setStoreName(store == null ? null : store.getStoreName());
        vo.setCreateTime(product.getCreateTime());
        vo.setUpdateTime(product.getUpdateTime());
        vo.setAuditTime(product.getAuditTime());
        vo.setAuditRemark(product.getAuditRemark());
        return vo;
    }

    private List<ProductImageVO> images(Long productId) {
        List<ProductImage> images = productImageMapper.selectList(new LambdaQueryWrapper<ProductImage>()
                .eq(ProductImage::getProductId, productId)
                .orderByAsc(ProductImage::getSort, ProductImage::getId));
        List<ProductImageVO> result = new ArrayList<>();
        for (ProductImage image : images) {
            ProductImageVO vo = new ProductImageVO();
            vo.setUrl(image.getUrl());
            vo.setObjectKey(image.getObjectKey());
            vo.setStorageType(image.getStorageType());
            vo.setSort(image.getSort());
            result.add(vo);
        }
        return result;
    }

    private List<ProductSkuVO> skus(Long productId) {
        List<ProductSku> skus = productSkuMapper.selectList(new LambdaQueryWrapper<ProductSku>()
                .eq(ProductSku::getProductId, productId)
                .eq(ProductSku::getStatus, "NORMAL")
                .orderByAsc(ProductSku::getId));
        List<ProductSkuVO> result = new ArrayList<>();
        for (ProductSku sku : skus) {
            ProductSkuVO vo = new ProductSkuVO();
            vo.setId(sku.getId());
            vo.setSkuCode(sku.getSkuCode());
            vo.setSpecJson(parseSpec(sku.getSpecJson()));
            vo.setSpecText(sku.getSpecText());
            vo.setPrice(sku.getPrice());
            vo.setStock(sku.getStock());
            int locked = sku.getLockedStock() == null ? 0 : sku.getLockedStock();
            vo.setAvailableStock((sku.getStock() == null ? 0 : sku.getStock()) - locked);
            vo.setStatus(sku.getStatus());
            result.add(vo);
        }
        return result;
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

    private StoreSimpleVO storeSimple(StoreInfo store) {
        StoreSimpleVO vo = new StoreSimpleVO();
        vo.setId(store.getId());
        vo.setStoreName(store.getStoreName());
        vo.setLogo(store.getLogo());
        vo.setDescription(store.getDescription());
        vo.setStatus(store.getStatus());
        return vo;
    }
}
