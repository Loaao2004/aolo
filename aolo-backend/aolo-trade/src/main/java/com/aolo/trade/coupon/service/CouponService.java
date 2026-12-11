package com.aolo.trade.coupon.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.common.TradeNoGenerator;
import com.aolo.trade.coupon.dto.CouponCreateDTO;
import com.aolo.trade.coupon.entity.Coupon;
import com.aolo.trade.coupon.entity.MemberCoupon;
import com.aolo.trade.coupon.mapper.CouponMapper;
import com.aolo.trade.coupon.mapper.MemberCouponMapper;
import com.aolo.trade.coupon.vo.CouponAvailableVO;
import com.aolo.trade.coupon.vo.CouponVO;
import com.aolo.trade.coupon.vo.MemberCouponVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 优惠券定义、领取与订单抵扣。
 */
@Service
public class CouponService {

    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_DISABLED = "DISABLED";
    private static final String MEMBER_UNUSED = "UNUSED";
    private static final String MEMBER_USED = "USED";
    private static final String MEMBER_EXPIRED = "EXPIRED";

    private final CouponMapper couponMapper;
    private final MemberCouponMapper memberCouponMapper;

    public CouponService(CouponMapper couponMapper, MemberCouponMapper memberCouponMapper) {
        this.couponMapper = couponMapper;
        this.memberCouponMapper = memberCouponMapper;
    }

    public PageResult<CouponVO> pagePlatform(String status, PageQuery pageQuery) {
        Page<Coupon> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<Coupon> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(Coupon::getStatus, status);
        }
        wrapper.orderByDesc(Coupon::getCreateTime);
        Page<Coupon> result = couponMapper.selectPage(page, wrapper);
        List<CouponVO> list = result.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    public CouponVO detailPlatform(String couponNo) {
        return toVO(getByNo(couponNo));
    }

    @Transactional
    public String create(Long platformUserId, CouponCreateDTO dto) {
        validate(dto);
        Coupon coupon = new Coupon();
        coupon.setCouponNo(TradeNoGenerator.generate("C"));
        coupon.setName(dto.getName().trim());
        coupon.setType("FULL_REDUCTION");
        coupon.setScope("PLATFORM");
        coupon.setThresholdAmount(dto.getThresholdAmount());
        coupon.setDiscountAmount(dto.getDiscountAmount());
        coupon.setTotalQuantity(dto.getTotalQuantity());
        coupon.setClaimedQuantity(0);
        coupon.setPerMemberLimit(dto.getPerMemberLimit());
        coupon.setStartTime(dto.getStartTime());
        coupon.setEndTime(dto.getEndTime());
        coupon.setStatus(STATUS_DRAFT);
        coupon.setDescription(dto.getDescription());
        coupon.setCreateBy(platformUserId);
        couponMapper.insert(coupon);
        return coupon.getCouponNo();
    }

    @Transactional
    public void update(String couponNo, CouponCreateDTO dto) {
        validate(dto);
        Coupon coupon = getByNo(couponNo);
        if (!STATUS_DRAFT.equals(coupon.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "只有草稿优惠券可以修改");
        }
        coupon.setName(dto.getName().trim());
        coupon.setThresholdAmount(dto.getThresholdAmount());
        coupon.setDiscountAmount(dto.getDiscountAmount());
        coupon.setTotalQuantity(dto.getTotalQuantity());
        coupon.setPerMemberLimit(dto.getPerMemberLimit());
        coupon.setStartTime(dto.getStartTime());
        coupon.setEndTime(dto.getEndTime());
        coupon.setDescription(dto.getDescription());
        couponMapper.updateById(coupon);
    }

    @Transactional
    public void activate(String couponNo) {
        Coupon coupon = getByNo(couponNo);
        if (!STATUS_DRAFT.equals(coupon.getStatus()) && !STATUS_DISABLED.equals(coupon.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前状态不能启用");
        }
        if (!coupon.getEndTime().isAfter(LocalDateTime.now())) {
            throw new BizException(ErrorCode.CONFLICT, "优惠券已过期，不能启用");
        }
        coupon.setStatus(STATUS_ACTIVE);
        couponMapper.updateById(coupon);
    }

    @Transactional
    public void disable(String couponNo) {
        Coupon coupon = getByNo(couponNo);
        if (STATUS_DISABLED.equals(coupon.getStatus())) {
            return;
        }
        coupon.setStatus(STATUS_DISABLED);
        couponMapper.updateById(coupon);
    }

    public List<CouponAvailableVO> available(Long memberId) {
        LocalDateTime now = LocalDateTime.now();
        List<Coupon> coupons = couponMapper.selectList(new LambdaQueryWrapper<Coupon>()
                .eq(Coupon::getStatus, STATUS_ACTIVE)
                .le(Coupon::getStartTime, now)
                .ge(Coupon::getEndTime, now)
                .apply("claimed_quantity < total_quantity")
                .orderByDesc(Coupon::getCreateTime)
                .last("LIMIT 100"));
        if (coupons.isEmpty()) {
            return List.of();
        }
        Set<Long> claimedIds = memberCouponMapper.selectList(new LambdaQueryWrapper<MemberCoupon>()
                        .eq(MemberCoupon::getMemberId, memberId)
                        .in(MemberCoupon::getCouponId, coupons.stream().map(Coupon::getId).toList()))
                .stream().map(MemberCoupon::getCouponId).collect(Collectors.toSet());
        return coupons.stream().map(coupon -> {
            CouponAvailableVO vo = new CouponAvailableVO();
            fillCouponFields(vo, coupon);
            boolean claimed = claimedIds.contains(coupon.getId());
            vo.setClaimed(claimed);
            vo.setCanClaim(!claimed);
            return vo;
        }).toList();
    }

    @Transactional
    public String claim(Long memberId, String couponNo) {
        Coupon coupon = getByNo(couponNo);
        LocalDateTime now = LocalDateTime.now();
        if (!STATUS_ACTIVE.equals(coupon.getStatus())
                || coupon.getStartTime().isAfter(now) || coupon.getEndTime().isBefore(now)) {
            throw new BizException(ErrorCode.CONFLICT, "优惠券不在领取时间");
        }
        Long exists = memberCouponMapper.selectCount(new LambdaQueryWrapper<MemberCoupon>()
                .eq(MemberCoupon::getCouponId, coupon.getId())
                .eq(MemberCoupon::getMemberId, memberId));
        if (exists != null && exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "您已领取过该优惠券");
        }
        if (couponMapper.claimOne(coupon.getId()) == 0) {
            throw new BizException(ErrorCode.CONFLICT, "优惠券已抢光或不在领取时间");
        }
        MemberCoupon memberCoupon = new MemberCoupon();
        memberCoupon.setMemberCouponNo(TradeNoGenerator.generate("MC"));
        memberCoupon.setCouponId(coupon.getId());
        memberCoupon.setMemberId(memberId);
        memberCoupon.setStatus(MEMBER_UNUSED);
        memberCoupon.setReceiveTime(now);
        memberCoupon.setDiscountAmount(BigDecimal.ZERO);
        try {
            memberCouponMapper.insert(memberCoupon);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.CONFLICT, "您已领取过该优惠券");
        }
        return memberCoupon.getMemberCouponNo();
    }

    public List<MemberCouponVO> myCoupons(Long memberId, String status) {
        List<MemberCoupon> list = memberCouponMapper.selectList(new LambdaQueryWrapper<MemberCoupon>()
                .eq(MemberCoupon::getMemberId, memberId)
                .orderByDesc(MemberCoupon::getReceiveTime)
                .last("LIMIT 200"));
        if (list.isEmpty()) {
            return List.of();
        }
        List<Coupon> coupons = couponMapper.selectBatchIds(list.stream()
                .map(MemberCoupon::getCouponId).distinct().toList());
        java.util.Map<Long, Coupon> couponMap = coupons.stream()
                .collect(Collectors.toMap(Coupon::getId, coupon -> coupon));
        LocalDateTime now = LocalDateTime.now();
        return list.stream()
                .map(memberCoupon -> toMemberCouponVO(memberCoupon, couponMap.get(memberCoupon.getCouponId()), now, false))
                .filter(vo -> !StringUtils.hasText(status) || status.equalsIgnoreCase(vo.getStatus()))
                .toList();
    }

    public List<MemberCouponVO> usableCoupons(Long memberId, BigDecimal amount) {
        return usableCoupons(memberId, amount, null);
    }

    public List<MemberCouponVO> usableCoupons(Long memberId, BigDecimal amount,
                                              Map<Long, BigDecimal> storeTotals) {
        BigDecimal goodsAmount = amount == null ? BigDecimal.ZERO : amount;
        LocalDateTime now = LocalDateTime.now();
        List<MemberCoupon> list = memberCouponMapper.selectList(new LambdaQueryWrapper<MemberCoupon>()
                .eq(MemberCoupon::getMemberId, memberId)
                .eq(MemberCoupon::getStatus, MEMBER_UNUSED)
                .orderByDesc(MemberCoupon::getReceiveTime)
                .last("LIMIT 100"));
        if (list.isEmpty()) {
            return List.of();
        }
        java.util.Map<Long, Coupon> couponMap = couponMapper.selectBatchIds(list.stream()
                        .map(MemberCoupon::getCouponId).distinct().toList())
                .stream().collect(Collectors.toMap(Coupon::getId, coupon -> coupon));
        return list.stream()
                .filter(memberCoupon -> {
                    Coupon coupon = couponMap.get(memberCoupon.getCouponId());
                    if (coupon == null) {
                        return false;
                    }
                    BigDecimal eligible = eligibleAmount(coupon, goodsAmount, storeTotals);
                    return eligible != null
                            && coupon.getThresholdAmount().compareTo(eligible) <= 0;
                })
                .map(memberCoupon -> toMemberCouponVO(memberCoupon,
                        couponMap.get(memberCoupon.getCouponId()), now, true))
                .filter(vo -> Boolean.TRUE.equals(vo.getUsable()))
                .toList();
    }

    /**
     * 平台券作用于全部商品；店铺券只作用于该店铺商品，店铺不在本次结算中则不可用。
     */
    private BigDecimal eligibleAmount(Coupon coupon, BigDecimal goodsTotal,
                                      Map<Long, BigDecimal> storeTotals) {
        if ("STORE".equalsIgnoreCase(coupon.getScope())) {
            if (coupon.getStoreId() == null || storeTotals == null
                    || !storeTotals.containsKey(coupon.getStoreId())) {
                return null;
            }
            return storeTotals.get(coupon.getStoreId());
        }
        return goodsTotal == null ? BigDecimal.ZERO : goodsTotal;
    }

    /**
     * 下单校验并锁定会员优惠券。
     */
    @Transactional
    public CouponUseResult validateForOrder(Long memberId, Long memberCouponId, BigDecimal goodsTotal,
                                            Map<Long, BigDecimal> storeTotals) {
        MemberCoupon memberCoupon = memberCouponMapper.selectOne(new LambdaQueryWrapper<MemberCoupon>()
                .eq(MemberCoupon::getId, memberCouponId)
                .last("FOR UPDATE"));
        if (memberCoupon == null || !memberId.equals(memberCoupon.getMemberId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "优惠券不存在");
        }
        if (!MEMBER_UNUSED.equals(memberCoupon.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "优惠券已使用或已失效");
        }
        Coupon coupon = couponMapper.selectById(memberCoupon.getCouponId());
        if (coupon == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "优惠券不存在");
        }
        LocalDateTime now = LocalDateTime.now();
        if (!STATUS_ACTIVE.equals(coupon.getStatus())
                || coupon.getStartTime().isAfter(now) || coupon.getEndTime().isBefore(now)) {
            throw new BizException(ErrorCode.CONFLICT, "优惠券已过期或已停用");
        }
        BigDecimal eligible = eligibleAmount(coupon, goodsTotal, storeTotals);
        if (eligible == null) {
            throw new BizException(ErrorCode.CONFLICT, "该优惠券仅限指定店铺商品使用");
        }
        if (coupon.getThresholdAmount().compareTo(eligible) > 0) {
            throw new BizException(ErrorCode.CONFLICT,
                    "STORE".equalsIgnoreCase(coupon.getScope())
                            ? "该店铺商品金额未达到优惠券使用门槛"
                            : "订单金额未达到优惠券使用门槛");
        }
        BigDecimal discount = coupon.getDiscountAmount().min(eligible);
        return new CouponUseResult(memberCoupon, coupon, discount);
    }

    /**
     * 结算预览：不锁定，只计算优惠金额。
     */
    public CouponPreview preview(Long memberId, Long memberCouponId, BigDecimal goodsTotal,
                                 Map<Long, BigDecimal> storeTotals) {
        MemberCoupon memberCoupon = memberCouponMapper.selectById(memberCouponId);
        if (memberCoupon == null || !memberId.equals(memberCoupon.getMemberId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "优惠券不存在");
        }
        if (!MEMBER_UNUSED.equals(memberCoupon.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "优惠券已使用或已失效");
        }
        Coupon coupon = couponMapper.selectById(memberCoupon.getCouponId());
        if (coupon == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "优惠券不存在");
        }
        LocalDateTime now = LocalDateTime.now();
        if (!STATUS_ACTIVE.equals(coupon.getStatus())
                || coupon.getStartTime().isAfter(now) || coupon.getEndTime().isBefore(now)) {
            throw new BizException(ErrorCode.CONFLICT, "优惠券已过期或已停用");
        }
        BigDecimal eligible = eligibleAmount(coupon, goodsTotal, storeTotals);
        if (eligible == null) {
            throw new BizException(ErrorCode.CONFLICT, "该优惠券仅限指定店铺商品使用");
        }
        if (coupon.getThresholdAmount().compareTo(eligible) > 0) {
            throw new BizException(ErrorCode.CONFLICT,
                    "STORE".equalsIgnoreCase(coupon.getScope())
                            ? "该店铺商品金额未达到优惠券使用门槛"
                            : "订单金额未达到优惠券使用门槛");
        }
        return new CouponPreview(coupon.getDiscountAmount().min(eligible), coupon.getName());
    }

    @Transactional
    public void markUsed(Long memberCouponId, Long orderMainId, BigDecimal discountAmount) {
        int updated = memberCouponMapper.update(null, new LambdaUpdateWrapper<MemberCoupon>()
                .eq(MemberCoupon::getId, memberCouponId)
                .eq(MemberCoupon::getStatus, MEMBER_UNUSED)
                .set(MemberCoupon::getStatus, MEMBER_USED)
                .set(MemberCoupon::getUseTime, LocalDateTime.now())
                .set(MemberCoupon::getOrderMainId, orderMainId)
                .set(MemberCoupon::getDiscountAmount, discountAmount));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "优惠券状态已变化，请重新选择");
        }
    }

    /**
     * 订单取消/超时关闭时返还优惠券。
     */
    @Transactional
    public void releaseCoupon(Long memberCouponId, Long orderMainId) {
        if (memberCouponId == null) {
            return;
        }
        memberCouponMapper.update(null, new LambdaUpdateWrapper<MemberCoupon>()
                .eq(MemberCoupon::getId, memberCouponId)
                .eq(MemberCoupon::getStatus, MEMBER_USED)
                .eq(MemberCoupon::getOrderMainId, orderMainId)
                .set(MemberCoupon::getStatus, MEMBER_UNUSED)
                .set(MemberCoupon::getUseTime, null)
                .set(MemberCoupon::getOrderMainId, null)
                .set(MemberCoupon::getDiscountAmount, BigDecimal.ZERO));
    }

    public Coupon getByNo(String couponNo) {
        Coupon coupon = couponMapper.selectOne(new LambdaQueryWrapper<Coupon>()
                .eq(Coupon::getCouponNo, couponNo));
        if (coupon == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "优惠券不存在");
        }
        return coupon;
    }

    private void validate(CouponCreateDTO dto) {
        if (dto.getDiscountAmount().compareTo(dto.getThresholdAmount()) >= 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "优惠金额必须小于使用门槛");
        }
        if (dto.getPerMemberLimit() != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "首期仅支持每人限领 1 张");
        }
        if (!dto.getEndTime().isAfter(dto.getStartTime())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "失效时间必须晚于生效时间");
        }
    }

    private CouponVO toVO(Coupon coupon) {
        CouponVO vo = new CouponVO();
        fillCouponFields(vo, coupon);
        Long used = memberCouponMapper.selectCount(new LambdaQueryWrapper<MemberCoupon>()
                .eq(MemberCoupon::getCouponId, coupon.getId())
                .eq(MemberCoupon::getStatus, MEMBER_USED));
        vo.setUsedCount(used == null ? 0L : used);
        BigDecimal discountTotal = memberCouponMapper.sumUsedDiscount(coupon.getId());
        vo.setDiscountTotal(discountTotal == null ? BigDecimal.ZERO : discountTotal);
        return vo;
    }

    private void fillCouponFields(CouponVO vo, Coupon coupon) {
        vo.setCouponNo(coupon.getCouponNo());
        vo.setName(coupon.getName());
        vo.setType(coupon.getType());
        vo.setScope(coupon.getScope());
        vo.setStoreId(coupon.getStoreId());
        vo.setThresholdAmount(coupon.getThresholdAmount());
        vo.setDiscountAmount(coupon.getDiscountAmount());
        vo.setTotalQuantity(coupon.getTotalQuantity());
        vo.setClaimedQuantity(coupon.getClaimedQuantity());
        vo.setPerMemberLimit(coupon.getPerMemberLimit());
        vo.setStartTime(coupon.getStartTime());
        vo.setEndTime(coupon.getEndTime());
        vo.setStatus(coupon.getStatus());
        vo.setDescription(coupon.getDescription());
        vo.setCreateTime(coupon.getCreateTime());
        vo.setUpdateTime(coupon.getUpdateTime());
    }

    private MemberCouponVO toMemberCouponVO(MemberCoupon memberCoupon, Coupon coupon,
                                            LocalDateTime now, boolean checkUsable) {
        MemberCouponVO vo = new MemberCouponVO();
        vo.setMemberCouponId(memberCoupon.getId());
        vo.setMemberCouponNo(memberCoupon.getMemberCouponNo());
        vo.setStatus(memberCoupon.getStatus());
        vo.setReceiveTime(memberCoupon.getReceiveTime());
        vo.setUseTime(memberCoupon.getUseTime());
        vo.setOrderMainId(memberCoupon.getOrderMainId());
        vo.setActualDiscountAmount(memberCoupon.getDiscountAmount());
        if (coupon == null) {
            vo.setStatus(MEMBER_EXPIRED);
            vo.setUsable(false);
            return vo;
        }
        vo.setCouponNo(coupon.getCouponNo());
        vo.setName(coupon.getName());
        vo.setType(coupon.getType());
        vo.setScope(coupon.getScope());
        vo.setStoreId(coupon.getStoreId());
        vo.setThresholdAmount(coupon.getThresholdAmount());
        vo.setDiscountAmount(coupon.getDiscountAmount());
        vo.setStartTime(coupon.getStartTime());
        vo.setEndTime(coupon.getEndTime());
        vo.setDescription(coupon.getDescription());
        boolean expired = !STATUS_ACTIVE.equals(coupon.getStatus())
                || coupon.getEndTime().isBefore(now) || coupon.getStartTime().isAfter(now);
        if (MEMBER_UNUSED.equals(memberCoupon.getStatus()) && expired) {
            vo.setStatus(MEMBER_EXPIRED);
        }
        if (checkUsable) {
            vo.setUsable(MEMBER_UNUSED.equals(memberCoupon.getStatus()) && !expired);
        }
        return vo;
    }

    public record CouponUseResult(MemberCoupon memberCoupon, Coupon coupon, BigDecimal discountAmount) {
    }

    public record CouponPreview(BigDecimal discountAmount, String couponName) {
    }
}
