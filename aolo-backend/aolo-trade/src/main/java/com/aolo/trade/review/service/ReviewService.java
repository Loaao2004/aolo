package com.aolo.trade.review.service;

import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.account.member.entity.Member;
import com.aolo.account.member.mapper.MemberMapper;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.trade.order.entity.OrderItem;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.mapper.OrderItemMapper;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.aolo.trade.review.dto.ReviewCreateDTO;
import com.aolo.trade.review.dto.ReviewReplyDTO;
import com.aolo.trade.review.entity.ProductFavorite;
import com.aolo.trade.review.entity.ProductReview;
import com.aolo.trade.review.mapper.ProductFavoriteMapper;
import com.aolo.trade.review.mapper.ProductReviewMapper;
import com.aolo.trade.review.vo.FavoriteStatusVO;
import com.aolo.trade.review.vo.FavoriteVO;
import com.aolo.trade.review.vo.PendingReviewVO;
import com.aolo.trade.review.vo.ProductReviewPageVO;
import com.aolo.trade.review.vo.ReviewVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 商品评价与收藏服务。
 */
@Service
public class ReviewService {

    private final ProductReviewMapper reviewMapper;
    private final ProductFavoriteMapper favoriteMapper;
    private final OrderItemMapper orderItemMapper;
    private final OrderSubMapper orderSubMapper;
    private final OrderMainMapper orderMainMapper;
    private final ProductMapper productMapper;
    private final MemberMapper memberMapper;
    private final MerchantAccessService merchantAccessService;
    private final ObjectMapper objectMapper;

    public ReviewService(ProductReviewMapper reviewMapper,
                         ProductFavoriteMapper favoriteMapper,
                         OrderItemMapper orderItemMapper,
                         OrderSubMapper orderSubMapper,
                         OrderMainMapper orderMainMapper,
                         ProductMapper productMapper,
                         MemberMapper memberMapper,
                         MerchantAccessService merchantAccessService,
                         ObjectMapper objectMapper) {
        this.reviewMapper = reviewMapper;
        this.favoriteMapper = favoriteMapper;
        this.orderItemMapper = orderItemMapper;
        this.orderSubMapper = orderSubMapper;
        this.orderMainMapper = orderMainMapper;
        this.productMapper = productMapper;
        this.memberMapper = memberMapper;
        this.merchantAccessService = merchantAccessService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public Long createReview(Long memberId, ReviewCreateDTO dto) {
        OrderItem item = orderItemMapper.selectById(dto.getOrderItemId());
        if (item == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "订单项不存在");
        }
        OrderSub sub = orderSubMapper.selectById(item.getOrderSubId());
        OrderMain main = orderMainMapper.selectById(item.getMainOrderId());
        if (sub == null || main == null || !memberId.equals(main.getMemberId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "订单项不存在");
        }
        if (!"COMPLETED".equals(sub.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "订单完成后才能评价");
        }
        Long exists = reviewMapper.selectCount(new LambdaQueryWrapper<ProductReview>()
                .eq(ProductReview::getOrderItemId, item.getId()));
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "该商品已评价");
        }
        ProductReview review = new ProductReview();
        review.setOrderItemId(item.getId());
        review.setMainOrderId(item.getMainOrderId());
        review.setSubOrderId(item.getOrderSubId());
        review.setProductId(item.getProductId());
        review.setSkuId(item.getSkuId());
        review.setMemberId(memberId);
        review.setMerchantId(sub.getMerchantId());
        review.setStoreId(sub.getStoreId());
        review.setProductName(item.getProductName());
        review.setProductImage(item.getProductImage());
        review.setSkuSpec(item.getSkuSpec());
        review.setRating(dto.getRating());
        review.setContent(dto.getContent());
        review.setImages(writeImages(dto.getImages()));
        review.setAnonymous(Boolean.TRUE.equals(dto.getAnonymous()));
        review.setStatus("PUBLISHED");
        reviewMapper.insert(review);
        return review.getId();
    }

    public PageResult<ReviewVO> pageMyReviews(Long memberId, PageQuery pageQuery) {
        Page<ProductReview> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        Page<ProductReview> result = reviewMapper.selectPage(page, new LambdaQueryWrapper<ProductReview>()
                .eq(ProductReview::getMemberId, memberId)
                .orderByDesc(ProductReview::getCreateTime));
        Map<Long, Member> memberMap = memberMap(result.getRecords().stream()
                .map(ProductReview::getMemberId).collect(Collectors.toSet()));
        OrderMaps orderMaps = loadOrderMaps(result.getRecords());
        List<ReviewVO> list = result.getRecords().stream()
                .map(review -> toReviewVO(review, memberMap, orderMaps, false))
                .toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    public List<PendingReviewVO> pendingReviews(Long memberId) {
        List<OrderMain> mains = orderMainMapper.selectList(new LambdaQueryWrapper<OrderMain>()
                .eq(OrderMain::getMemberId, memberId)
                .orderByDesc(OrderMain::getCreateTime)
                .last("LIMIT 200"));
        if (mains.isEmpty()) {
            return List.of();
        }
        Map<Long, OrderMain> mainMap = mains.stream()
                .collect(Collectors.toMap(OrderMain::getId, Function.identity()));
        List<OrderSub> subs = orderSubMapper.selectList(new LambdaQueryWrapper<OrderSub>()
                .in(OrderSub::getMainOrderId, mainMap.keySet())
                .eq(OrderSub::getStatus, "COMPLETED"));
        if (subs.isEmpty()) {
            return List.of();
        }
        Map<Long, OrderSub> subMap = subs.stream()
                .collect(Collectors.toMap(OrderSub::getId, Function.identity()));
        List<OrderItem> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .in(OrderItem::getOrderSubId, subMap.keySet()));
        if (items.isEmpty()) {
            return List.of();
        }
        Set<Long> reviewed = reviewMapper.selectList(new LambdaQueryWrapper<ProductReview>()
                        .in(ProductReview::getOrderItemId, items.stream().map(OrderItem::getId).toList()))
                .stream().map(ProductReview::getOrderItemId).collect(Collectors.toSet());
        List<PendingReviewVO> list = new ArrayList<>();
        for (OrderItem item : items) {
            if (reviewed.contains(item.getId())) {
                continue;
            }
            OrderSub sub = subMap.get(item.getOrderSubId());
            OrderMain main = sub == null ? null : mainMap.get(sub.getMainOrderId());
            PendingReviewVO vo = new PendingReviewVO();
            vo.setOrderItemId(item.getId());
            vo.setMainOrderId(item.getMainOrderId());
            vo.setSubOrderId(item.getOrderSubId());
            vo.setOrderNo(main == null ? null : main.getOrderNo());
            vo.setSubOrderNo(sub == null ? null : sub.getSubOrderNo());
            vo.setProductId(item.getProductId());
            vo.setProductName(item.getProductName());
            vo.setProductImage(item.getProductImage());
            vo.setSkuSpec(item.getSkuSpec());
            vo.setPrice(item.getPrice());
            vo.setQuantity(item.getQuantity());
            vo.setReceiveTime(sub == null ? null : sub.getReceiveTime());
            list.add(vo);
        }
        list.sort(Comparator.comparing(PendingReviewVO::getReceiveTime,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return list.size() > 200 ? list.subList(0, 200) : list;
    }

    public ProductReviewPageVO pageProductReviews(Long productId, PageQuery pageQuery) {
        Product product = productMapper.selectById(productId);
        if (product == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "商品不存在");
        }
        Page<ProductReview> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        Page<ProductReview> result = reviewMapper.selectPage(page, new LambdaQueryWrapper<ProductReview>()
                .eq(ProductReview::getProductId, productId)
                .eq(ProductReview::getStatus, "PUBLISHED")
                .orderByDesc(ProductReview::getCreateTime));
        Map<Long, Member> memberMap = memberMap(result.getRecords().stream()
                .map(ProductReview::getMemberId).collect(Collectors.toSet()));
        List<ReviewVO> list = result.getRecords().stream()
                .map(review -> toReviewVO(review, memberMap, null, true))
                .toList();
        BigDecimal average = reviewMapper.averageRating(productId);
        ProductReviewPageVO vo = new ProductReviewPageVO();
        vo.setAverageRating(average == null ? BigDecimal.ZERO
                : average.setScale(1, RoundingMode.HALF_UP));
        vo.setReviewCount(result.getTotal());
        vo.setReviews(PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list));
        return vo;
    }

    public PageResult<ReviewVO> pageMerchantReviews(Long merchantUserId, String status, PageQuery pageQuery) {
        Long merchantId = merchantAccessService.requireActiveUser(merchantUserId).getMerchantId();
        Page<ProductReview> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<ProductReview> wrapper = new LambdaQueryWrapper<ProductReview>()
                .eq(ProductReview::getMerchantId, merchantId);
        if (StringUtils.hasText(status)) {
            wrapper.eq(ProductReview::getStatus, status);
        }
        wrapper.orderByDesc(ProductReview::getCreateTime);
        Page<ProductReview> result = reviewMapper.selectPage(page, wrapper);
        Map<Long, Member> memberMap = memberMap(result.getRecords().stream()
                .map(ProductReview::getMemberId).collect(Collectors.toSet()));
        OrderMaps orderMaps = loadOrderMaps(result.getRecords());
        List<ReviewVO> list = result.getRecords().stream()
                .map(review -> toReviewVO(review, memberMap, orderMaps, false))
                .toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    @Transactional
    public void reply(Long merchantUserId, Long reviewId, ReviewReplyDTO dto) {
        ProductReview review = reviewMapper.selectById(reviewId);
        if (review == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "评价不存在");
        }
        Long merchantId = merchantAccessService.requireActiveUser(merchantUserId).getMerchantId();
        if (!merchantId.equals(review.getMerchantId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "评价不存在");
        }
        review.setMerchantReply(dto.getReply());
        review.setReplyTime(LocalDateTime.now());
        reviewMapper.updateById(review);
    }

    @Transactional
    public FavoriteStatusVO toggleFavorite(Long memberId, Long productId) {
        Product product = productMapper.selectById(productId);
        if (product == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "商品不存在");
        }
        ProductFavorite existing = favoriteMapper.selectOne(new LambdaQueryWrapper<ProductFavorite>()
                .eq(ProductFavorite::getMemberId, memberId)
                .eq(ProductFavorite::getProductId, productId));
        boolean favorited;
        if (existing == null) {
            ProductFavorite favorite = new ProductFavorite();
            favorite.setMemberId(memberId);
            favorite.setProductId(productId);
            try {
                favoriteMapper.insert(favorite);
            } catch (DuplicateKeyException ignore) {
                // 并发收藏已存在，按已收藏处理
            }
            favorited = true;
        } else {
            favoriteMapper.deleteById(existing.getId());
            favorited = false;
        }
        Long count = favoriteMapper.selectCount(new LambdaQueryWrapper<ProductFavorite>()
                .eq(ProductFavorite::getProductId, productId));
        return new FavoriteStatusVO(favorited, count == null ? 0L : count);
    }

    public List<FavoriteVO> listFavorites(Long memberId) {
        List<ProductFavorite> favorites = favoriteMapper.selectList(new LambdaQueryWrapper<ProductFavorite>()
                .eq(ProductFavorite::getMemberId, memberId)
                .orderByDesc(ProductFavorite::getCreateTime)
                .last("LIMIT 200"));
        if (favorites.isEmpty()) {
            return List.of();
        }
        Map<Long, Product> productMap = productMapper.selectBatchIds(favorites.stream()
                        .map(ProductFavorite::getProductId).distinct().toList())
                .stream().collect(Collectors.toMap(Product::getId, Function.identity()));
        List<FavoriteVO> list = new ArrayList<>();
        for (ProductFavorite favorite : favorites) {
            Product product = productMap.get(favorite.getProductId());
            if (product == null) {
                continue;
            }
            FavoriteVO vo = new FavoriteVO();
            vo.setProductId(product.getId());
            vo.setProductName(product.getName());
            vo.setMainImage(product.getMainImage());
            vo.setMinPrice(product.getMinPrice());
            vo.setSaleStatus(product.getSaleStatus());
            vo.setCreateTime(favorite.getCreateTime());
            list.add(vo);
        }
        return list;
    }

    public FavoriteStatusVO favoriteStatus(Long memberId, Long productId) {
        Long count = favoriteMapper.selectCount(new LambdaQueryWrapper<ProductFavorite>()
                .eq(ProductFavorite::getMemberId, memberId)
                .eq(ProductFavorite::getProductId, productId));
        Long total = favoriteMapper.selectCount(new LambdaQueryWrapper<ProductFavorite>()
                .eq(ProductFavorite::getProductId, productId));
        return new FavoriteStatusVO(count != null && count > 0, total == null ? 0L : total);
    }

    private Map<Long, Member> memberMap(Set<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        return memberMapper.selectBatchIds(memberIds).stream()
                .collect(Collectors.toMap(Member::getId, Function.identity()));
    }

    private OrderMaps loadOrderMaps(List<ProductReview> reviews) {
        if (reviews.isEmpty()) {
            return new OrderMaps(Map.of(), Map.of());
        }
        Set<Long> mainIds = reviews.stream().map(ProductReview::getMainOrderId).collect(Collectors.toSet());
        Set<Long> subIds = reviews.stream().map(ProductReview::getSubOrderId).collect(Collectors.toSet());
        Map<Long, OrderMain> mainMap = orderMainMapper.selectBatchIds(mainIds).stream()
                .collect(Collectors.toMap(OrderMain::getId, Function.identity()));
        Map<Long, OrderSub> subMap = orderSubMapper.selectBatchIds(subIds).stream()
                .collect(Collectors.toMap(OrderSub::getId, Function.identity()));
        return new OrderMaps(mainMap, subMap);
    }

    private ReviewVO toReviewVO(ProductReview review, Map<Long, Member> memberMap,
                                OrderMaps orderMaps, boolean publicView) {
        ReviewVO vo = new ReviewVO();
        vo.setId(review.getId());
        vo.setRating(review.getRating());
        vo.setContent(review.getContent());
        vo.setImages(parseImages(review.getImages()));
        vo.setAnonymous(review.getAnonymous());
        vo.setMerchantReply(review.getMerchantReply());
        vo.setReplyTime(review.getReplyTime());
        vo.setCreateTime(review.getCreateTime());
        vo.setProductId(review.getProductId());
        vo.setProductName(review.getProductName());
        vo.setProductImage(review.getProductImage());
        vo.setSkuSpec(review.getSkuSpec());
        vo.setOrderItemId(review.getOrderItemId());
        vo.setMemberName(displayName(review.getMemberId(), review.getAnonymous(), memberMap));
        if (orderMaps != null) {
            OrderMain main = orderMaps.mainMap().get(review.getMainOrderId());
            OrderSub sub = orderMaps.subMap().get(review.getSubOrderId());
            vo.setOrderNo(main == null ? null : main.getOrderNo());
            vo.setSubOrderNo(sub == null ? null : sub.getSubOrderNo());
        }
        if (publicView) {
            vo.setOrderNo(null);
            vo.setSubOrderNo(null);
            vo.setOrderItemId(null);
        }
        return vo;
    }

    private String displayName(Long memberId, Boolean anonymous, Map<Long, Member> memberMap) {
        if (Boolean.TRUE.equals(anonymous)) {
            return "匿名用户";
        }
        Member member = memberMap.get(memberId);
        if (member != null && StringUtils.hasText(member.getNickname())) {
            return member.getNickname();
        }
        return "用户" + memberId;
    }

    private String writeImages(List<String> images) {
        if (images == null || images.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(images);
        } catch (Exception e) {
            return null;
        }
    }

    private List<String> parseImages(String images) {
        if (!StringUtils.hasText(images)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(images, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }

    private record OrderMaps(Map<Long, OrderMain> mainMap, Map<Long, OrderSub> subMap) {
    }
}
