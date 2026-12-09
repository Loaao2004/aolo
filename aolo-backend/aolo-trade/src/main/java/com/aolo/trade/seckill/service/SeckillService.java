package com.aolo.trade.seckill.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.product.category.service.CategoryService;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.entity.ProductSku;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.product.spu.mapper.ProductSkuMapper;
import com.aolo.trade.seckill.dto.SeckillActivityDTO;
import com.aolo.trade.seckill.dto.SeckillItemDTO;
import com.aolo.trade.seckill.entity.SeckillActivity;
import com.aolo.trade.seckill.entity.SeckillItem;
import com.aolo.trade.seckill.mapper.SeckillActivityMapper;
import com.aolo.trade.seckill.mapper.SeckillItemMapper;
import com.aolo.trade.seckill.vo.SeckillActivityDetailVO;
import com.aolo.trade.seckill.vo.SeckillActivityVO;
import com.aolo.trade.seckill.vo.SeckillItemVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 秒杀活动配置与公开查询。
 */
@Service
public class SeckillService {

    private static final String STATUS_ENABLED = "ENABLED";
    private static final String STATUS_DISABLED = "DISABLED";
    private static final String ITEM_ENABLED = "ENABLED";
    private static final String ITEM_DISABLED = "DISABLED";

    private final SeckillActivityMapper seckillActivityMapper;
    private final SeckillItemMapper seckillItemMapper;
    private final ProductMapper productMapper;
    private final ProductSkuMapper productSkuMapper;
    private final SeckillStockService seckillStockService;
    private final CategoryService categoryService;

    public SeckillService(SeckillActivityMapper seckillActivityMapper,
                          SeckillItemMapper seckillItemMapper,
                          ProductMapper productMapper,
                          ProductSkuMapper productSkuMapper,
                          SeckillStockService seckillStockService,
                          CategoryService categoryService) {
        this.seckillActivityMapper = seckillActivityMapper;
        this.seckillItemMapper = seckillItemMapper;
        this.productMapper = productMapper;
        this.productSkuMapper = productSkuMapper;
        this.seckillStockService = seckillStockService;
        this.categoryService = categoryService;
    }

    public PageResult<SeckillActivityVO> pagePlatform(String status, String keyword, PageQuery pageQuery) {
        Page<SeckillActivity> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<SeckillActivity> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(SeckillActivity::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.like(SeckillActivity::getName, keyword.trim());
        }
        wrapper.orderByDesc(SeckillActivity::getCreateTime).orderByDesc(SeckillActivity::getId);
        Page<SeckillActivity> result = seckillActivityMapper.selectPage(page, wrapper);

        List<Long> activityIds = result.getRecords().stream().map(SeckillActivity::getId).toList();
        Map<Long, Long> itemCounts = activityIds.isEmpty() ? Map.of()
                : seckillItemMapper.selectList(new LambdaQueryWrapper<SeckillItem>()
                        .in(SeckillItem::getActivityId, activityIds)).stream()
                .collect(Collectors.groupingBy(SeckillItem::getActivityId, Collectors.counting()));

        List<SeckillActivityVO> list = result.getRecords().stream()
                .map(activity -> toActivityVO(activity, itemCounts.getOrDefault(activity.getId(), 0L)))
                .toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    public SeckillActivityDetailVO platformDetail(Long id) {
        SeckillActivity activity = getActivity(id);
        return buildDetail(activity, false);
    }

    @Transactional
    public Long createActivity(Long platformUserId, SeckillActivityDTO dto) {
        validateActivity(dto);
        SeckillActivity activity = new SeckillActivity();
        applyActivity(activity, dto);
        activity.setStatus(Boolean.FALSE.equals(dto.getEnabled()) ? STATUS_DISABLED : STATUS_ENABLED);
        activity.setCreateBy(platformUserId);
        seckillActivityMapper.insert(activity);
        return activity.getId();
    }

    @Transactional
    public void updateActivity(Long id, SeckillActivityDTO dto) {
        validateActivity(dto);
        SeckillActivity activity = getActivity(id);
        applyActivity(activity, dto);
        if (dto.getEnabled() != null) {
            activity.setStatus(dto.getEnabled() ? STATUS_ENABLED : STATUS_DISABLED);
        }
        seckillActivityMapper.updateById(activity);
        if (dto.getEnabled() != null) {
            resetActivityStocks(id);
        }
    }

    @Transactional
    public void enableActivity(Long id) {
        SeckillActivity activity = getActivity(id);
        activity.setStatus(STATUS_ENABLED);
        seckillActivityMapper.updateById(activity);
        resetActivityStocks(id);
    }

    @Transactional
    public void disableActivity(Long id) {
        SeckillActivity activity = getActivity(id);
        activity.setStatus(STATUS_DISABLED);
        seckillActivityMapper.updateById(activity);
        resetActivityStocks(id);
    }

    @Transactional
    public void deleteActivity(Long id) {
        getActivity(id);
        if (seckillItemMapper.sumSoldByActivity(id) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "活动已有成交，不能删除");
        }
        List<SeckillItem> items = seckillItemMapper.selectList(new LambdaQueryWrapper<SeckillItem>()
                .eq(SeckillItem::getActivityId, id));
        seckillItemMapper.delete(new LambdaQueryWrapper<SeckillItem>()
                .eq(SeckillItem::getActivityId, id));
        seckillActivityMapper.deleteById(id);
        seckillStockService.resetStocks(items.stream().map(SeckillItem::getId).toList());
    }

    @Transactional
    public Long addItem(Long activityId, SeckillItemDTO dto) {
        SeckillActivity activity = getActivity(activityId);
        validateItem(dto);
        Long duplicated = seckillItemMapper.selectCount(new LambdaQueryWrapper<SeckillItem>()
                .eq(SeckillItem::getActivityId, activityId)
                .eq(SeckillItem::getSkuId, dto.getSkuId()));
        if (duplicated != null && duplicated > 0) {
            throw new BizException(ErrorCode.CONFLICT, "该 SKU 已在活动中");
        }
        validateProductSku(dto);

        SeckillItem item = new SeckillItem();
        item.setActivityId(activity.getId());
        applyItem(item, dto);
        item.setSoldCount(0);
        if (dto.getEnabled() == null || dto.getEnabled()) {
            item.setStatus(ITEM_ENABLED);
        } else {
            item.setStatus(ITEM_DISABLED);
        }
        seckillItemMapper.insert(item);
        seckillStockService.resetStock(item.getId());
        return item.getId();
    }

    @Transactional
    public void updateItem(Long itemId, SeckillItemDTO dto) {
        SeckillItem item = getItem(itemId);
        validateItem(dto);
        if (item.getSoldCount() != null && item.getSoldCount() > 0
                && (!item.getSkuId().equals(dto.getSkuId()) || !item.getProductId().equals(dto.getProductId()))) {
            throw new BizException(ErrorCode.CONFLICT, "已有成交，不能更换商品或 SKU");
        }
        if (item.getSoldCount() != null && dto.getSeckillStock() < item.getSoldCount()) {
            throw new BizException(ErrorCode.CONFLICT, "秒杀库存不能小于已售数量");
        }
        Long duplicated = seckillItemMapper.selectCount(new LambdaQueryWrapper<SeckillItem>()
                .eq(SeckillItem::getActivityId, item.getActivityId())
                .eq(SeckillItem::getSkuId, dto.getSkuId())
                .ne(SeckillItem::getId, itemId));
        if (duplicated != null && duplicated > 0) {
            throw new BizException(ErrorCode.CONFLICT, "该 SKU 已在活动中");
        }
        validateProductSku(dto);

        applyItem(item, dto);
        if (dto.getEnabled() != null) {
            item.setStatus(dto.getEnabled() ? ITEM_ENABLED : ITEM_DISABLED);
        }
        seckillItemMapper.updateById(item);
        seckillStockService.resetStock(itemId);
    }

    @Transactional
    public void deleteItem(Long itemId) {
        SeckillItem item = getItem(itemId);
        if (item.getSoldCount() != null && item.getSoldCount() > 0) {
            throw new BizException(ErrorCode.CONFLICT, "秒杀商品已有成交，不能删除");
        }
        seckillItemMapper.deleteById(itemId);
        seckillStockService.resetStock(itemId);
    }

    /**
     * 公开活动列表：启用且未结束，按开始时间升序。
     */
    public List<SeckillActivityDetailVO> publicActivities() {
        LocalDateTime now = LocalDateTime.now();
        List<SeckillActivity> activities = seckillActivityMapper.selectList(
                new LambdaQueryWrapper<SeckillActivity>()
                        .eq(SeckillActivity::getStatus, STATUS_ENABLED)
                        .gt(SeckillActivity::getEndTime, now)
                        .orderByAsc(SeckillActivity::getStartTime)
                        .orderByAsc(SeckillActivity::getId));
        return buildDetails(activities, true);
    }

    public SeckillActivityDetailVO publicActivity(Long id) {
        SeckillActivity activity = getActivity(id);
        if (!STATUS_ENABLED.equals(activity.getStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "秒杀活动不存在");
        }
        return buildDetail(activity, true);
    }

    private SeckillActivityDetailVO buildDetail(SeckillActivity activity, boolean enabledItemsOnly) {
        return buildDetails(List.of(activity), enabledItemsOnly).get(0);
    }

    private List<SeckillActivityDetailVO> buildDetails(List<SeckillActivity> activities, boolean enabledItemsOnly) {
        if (activities.isEmpty()) {
            return List.of();
        }
        List<Long> activityIds = activities.stream().map(SeckillActivity::getId).toList();
        LambdaQueryWrapper<SeckillItem> itemWrapper = new LambdaQueryWrapper<SeckillItem>()
                .in(SeckillItem::getActivityId, activityIds);
        if (enabledItemsOnly) {
            itemWrapper.eq(SeckillItem::getStatus, ITEM_ENABLED);
        }
        itemWrapper.orderByAsc(SeckillItem::getSortOrder).orderByAsc(SeckillItem::getId);
        List<SeckillItem> items = seckillItemMapper.selectList(itemWrapper);

        Set<Long> productIds = items.stream().map(SeckillItem::getProductId).collect(Collectors.toSet());
        Set<Long> skuIds = items.stream().map(SeckillItem::getSkuId).collect(Collectors.toSet());
        Map<Long, Product> productMap = productIds.isEmpty() ? Map.of()
                : productMapper.selectBatchIds(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        if (enabledItemsOnly) {
            Set<Long> hiddenCategoryIds = categoryService.hiddenCategoryIds();
            if (!hiddenCategoryIds.isEmpty()) {
                items = items.stream()
                        .filter(item -> {
                            Product product = productMap.get(item.getProductId());
                            return product == null || !hiddenCategoryIds.contains(product.getCategoryId());
                        })
                        .toList();
            }
        }
        Map<Long, ProductSku> skuMap = skuIds.isEmpty() ? Map.of()
                : productSkuMapper.selectBatchIds(skuIds).stream()
                .collect(Collectors.toMap(ProductSku::getId, Function.identity()));
        Map<Long, List<SeckillItem>> itemsByActivity = items.stream()
                .collect(Collectors.groupingBy(SeckillItem::getActivityId));

        LocalDateTime now = LocalDateTime.now();
        List<SeckillActivityDetailVO> result = new ArrayList<>();
        for (SeckillActivity activity : activities) {
            SeckillActivityDetailVO vo = new SeckillActivityDetailVO();
            vo.setId(activity.getId());
            vo.setName(activity.getName());
            vo.setDescription(activity.getDescription());
            vo.setStartTime(activity.getStartTime());
            vo.setEndTime(activity.getEndTime());
            vo.setStatus(activity.getStatus());
            vo.setPhase(phase(activity, now));
            vo.setServerTime(now);
            vo.setItems(itemsByActivity.getOrDefault(activity.getId(), List.of()).stream()
                    .map(item -> toItemVO(item, productMap.get(item.getProductId()), skuMap.get(item.getSkuId())))
                    .toList());
            result.add(vo);
        }
        return result;
    }

    private SeckillActivityVO toActivityVO(SeckillActivity activity, long itemCount) {
        SeckillActivityVO vo = new SeckillActivityVO();
        vo.setId(activity.getId());
        vo.setName(activity.getName());
        vo.setDescription(activity.getDescription());
        vo.setStartTime(activity.getStartTime());
        vo.setEndTime(activity.getEndTime());
        vo.setStatus(activity.getStatus());
        vo.setItemCount((int) itemCount);
        vo.setCreateTime(activity.getCreateTime());
        vo.setUpdateTime(activity.getUpdateTime());
        return vo;
    }

    private SeckillItemVO toItemVO(SeckillItem item, Product product, ProductSku sku) {
        SeckillItemVO vo = new SeckillItemVO();
        vo.setId(item.getId());
        vo.setActivityId(item.getActivityId());
        vo.setProductId(item.getProductId());
        vo.setSkuId(item.getSkuId());
        vo.setProductName(product == null ? null : product.getName());
        vo.setProductImage(product == null ? null : product.getMainImage());
        vo.setSkuSpec(sku == null ? null : sku.getSpecText());
        vo.setOriginalPrice(sku == null ? null : sku.getPrice());
        vo.setSeckillPrice(item.getSeckillPrice());
        vo.setSeckillStock(item.getSeckillStock());
        vo.setSoldCount(item.getSoldCount());
        int stock = item.getSeckillStock() == null ? 0 : item.getSeckillStock();
        int sold = item.getSoldCount() == null ? 0 : item.getSoldCount();
        vo.setRemainingStock(Math.max(0, stock - sold));
        vo.setPerMemberLimit(item.getPerMemberLimit());
        vo.setSortOrder(item.getSortOrder());
        vo.setStatus(item.getStatus());
        return vo;
    }

    private String phase(SeckillActivity activity, LocalDateTime now) {
        if (!STATUS_ENABLED.equals(activity.getStatus())) {
            return "DISABLED";
        }
        if (activity.getStartTime() != null && now.isBefore(activity.getStartTime())) {
            return "UPCOMING";
        }
        if (activity.getEndTime() != null && !now.isBefore(activity.getEndTime())) {
            return "ENDED";
        }
        return "ONGOING";
    }

    private SeckillActivity getActivity(Long id) {
        SeckillActivity activity = seckillActivityMapper.selectById(id);
        if (activity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "秒杀活动不存在");
        }
        return activity;
    }

    private SeckillItem getItem(Long id) {
        SeckillItem item = seckillItemMapper.selectById(id);
        if (item == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "秒杀商品不存在");
        }
        return item;
    }

    private void resetActivityStocks(Long activityId) {
        List<SeckillItem> items = seckillItemMapper.selectList(new LambdaQueryWrapper<SeckillItem>()
                .eq(SeckillItem::getActivityId, activityId));
        seckillStockService.resetStocks(items.stream().map(SeckillItem::getId).toList());
    }

    private void validateActivity(SeckillActivityDTO dto) {
        if (!dto.getEndTime().isAfter(dto.getStartTime())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "结束时间必须晚于开始时间");
        }
    }

    private void validateItem(SeckillItemDTO dto) {
        if (dto.getSeckillPrice() == null || dto.getSeckillPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "秒杀价必须大于 0");
        }
        if (dto.getSeckillStock() == null || dto.getSeckillStock() < 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "秒杀库存至少为 1");
        }
        if (dto.getPerMemberLimit() != null && dto.getPerMemberLimit() < 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "每人限购至少为 1");
        }
    }

    private ProductSku validateProductSku(SeckillItemDTO dto) {
        Product product = productMapper.selectById(dto.getProductId());
        if (product == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "商品不存在");
        }
        ProductSku sku = productSkuMapper.selectById(dto.getSkuId());
        if (sku == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "SKU 不存在");
        }
        if (!product.getId().equals(sku.getProductId())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "SKU 不属于该商品");
        }
        if (sku.getPrice() != null && dto.getSeckillPrice().compareTo(sku.getPrice()) > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "秒杀价不能高于原价");
        }
        return sku;
    }

    private void applyActivity(SeckillActivity activity, SeckillActivityDTO dto) {
        activity.setName(dto.getName().trim());
        activity.setDescription(dto.getDescription());
        activity.setStartTime(dto.getStartTime());
        activity.setEndTime(dto.getEndTime());
    }

    private void applyItem(SeckillItem item, SeckillItemDTO dto) {
        item.setProductId(dto.getProductId());
        item.setSkuId(dto.getSkuId());
        item.setSeckillPrice(dto.getSeckillPrice());
        item.setSeckillStock(dto.getSeckillStock());
        item.setPerMemberLimit(dto.getPerMemberLimit() == null ? 1 : dto.getPerMemberLimit());
        item.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
    }
}
