package com.aolo.trade.aftersale.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.metrics.BusinessMetrics;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.aftersale.constant.AfterSaleStatus;
import com.aolo.trade.aftersale.dto.AfterSaleApplyDTO;
import com.aolo.trade.aftersale.dto.AfterSaleArbitrateDTO;
import com.aolo.trade.aftersale.dto.AfterSaleAuditDTO;
import com.aolo.trade.aftersale.dto.AfterSaleItemDTO;
import com.aolo.trade.aftersale.dto.AfterSaleReturnDTO;
import com.aolo.trade.aftersale.entity.AfterSale;
import com.aolo.trade.aftersale.entity.AfterSaleItem;
import com.aolo.trade.aftersale.entity.AfterSaleLog;
import com.aolo.trade.aftersale.entity.RefundRecord;
import com.aolo.trade.aftersale.mapper.AfterSaleItemMapper;
import com.aolo.trade.aftersale.mapper.AfterSaleMapper;
import com.aolo.trade.aftersale.mapper.RefundRecordMapper;
import com.aolo.trade.aftersale.vo.AfterSaleDetailVO;
import com.aolo.trade.aftersale.vo.AfterSaleItemVO;
import com.aolo.trade.aftersale.vo.AfterSaleListVO;
import com.aolo.trade.aftersale.vo.AfterSaleLogVO;
import com.aolo.trade.aftersale.vo.RefundRecordVO;
import com.aolo.trade.order.entity.OrderItem;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.mapper.OrderItemMapper;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.aolo.trade.order.service.OrderService;
import com.aolo.trade.notification.service.NotificationService;
import com.aolo.trade.port.MerchantAccessPort;
import com.aolo.trade.port.StoreQueryPort;
import com.aolo.trade.port.dto.StoreInfo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 售后核心服务：买家申请、商家处理、平台仲裁。
 */
@Service
public class AfterSaleService {

    private static final Set<String> APPLYABLE_SUB_STATUSES = Set.of(
            "TO_SHIP", "SHIPPED", "COMPLETED", "PARTIAL_REFUNDED");
    private static final Set<String> CANCELABLE = Set.of(
            AfterSaleStatus.PENDING_MERCHANT, AfterSaleStatus.WAIT_BUYER_RETURN,
            AfterSaleStatus.PLATFORM_PENDING);

    private final AfterSaleMapper afterSaleMapper;
    private final AfterSaleItemMapper afterSaleItemMapper;
    private final RefundRecordMapper refundRecordMapper;
    private final OrderMainMapper orderMainMapper;
    private final OrderSubMapper orderSubMapper;
    private final OrderItemMapper orderItemMapper;
    private final StoreQueryPort storeQueryPort;
    private final MerchantAccessPort merchantAccessPort;
    private final AfterSaleLogService afterSaleLogService;
    private final RefundService refundService;
    private final OrderService orderService;
    private final ObjectMapper objectMapper;
    private final BusinessMetrics metrics;
    private final NotificationService notificationService;
    private final AfterSaleSlaConfigService afterSaleSlaConfigService;

    public AfterSaleService(AfterSaleMapper afterSaleMapper,
                            AfterSaleItemMapper afterSaleItemMapper,
                            RefundRecordMapper refundRecordMapper,
                            OrderMainMapper orderMainMapper,
                            OrderSubMapper orderSubMapper,
                            OrderItemMapper orderItemMapper,
                            StoreQueryPort storeQueryPort,
                            MerchantAccessPort merchantAccessPort,
                            AfterSaleLogService afterSaleLogService,
                            RefundService refundService,
                            OrderService orderService,
                            ObjectMapper objectMapper,
                            BusinessMetrics metrics,
                            NotificationService notificationService,
                            AfterSaleSlaConfigService afterSaleSlaConfigService) {
        this.afterSaleMapper = afterSaleMapper;
        this.afterSaleItemMapper = afterSaleItemMapper;
        this.refundRecordMapper = refundRecordMapper;
        this.orderMainMapper = orderMainMapper;
        this.orderSubMapper = orderSubMapper;
        this.orderItemMapper = orderItemMapper;
        this.storeQueryPort = storeQueryPort;
        this.merchantAccessPort = merchantAccessPort;
        this.afterSaleLogService = afterSaleLogService;
        this.refundService = refundService;
        this.orderService = orderService;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
        this.notificationService = notificationService;
        this.afterSaleSlaConfigService = afterSaleSlaConfigService;
    }

    /**
     * 买家申请售后。
     */
    @Transactional
    public String apply(Long memberId, AfterSaleApplyDTO dto) {
        OrderSub sub = orderSubMapper.selectOne(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getSubOrderNo, dto.getSubOrderNo())
                .last("FOR UPDATE"));
        if (sub == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "子订单不存在");
        }
        OrderMain main = orderMainMapper.selectById(sub.getMainOrderId());
        if (main == null || !memberId.equals(main.getMemberId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "订单不存在");
        }
        if (!APPLYABLE_SUB_STATUSES.contains(sub.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前子订单不能申请售后");
        }
        Long active = afterSaleMapper.selectCount(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getSubOrderId, sub.getId())
                .in(AfterSale::getStatus, AfterSaleStatus.ACTIVE_STATUSES));
        if (active != null && active > 0) {
            throw new BizException(ErrorCode.CONFLICT, "该子订单已有进行中的售后");
        }

        String type = dto.getType().trim().toUpperCase();
        if (!AfterSaleStatus.TYPE_REFUND_ONLY.equals(type)
                && !AfterSaleStatus.TYPE_RETURN_REFUND.equals(type)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "售后类型不正确");
        }

        List<OrderItem> orderItems = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderSubId, sub.getId()));
        Map<Long, OrderItem> itemMap = orderItems.stream()
                .collect(Collectors.toMap(OrderItem::getId, Function.identity()));
        if (itemMap.isEmpty()) {
            throw new BizException(ErrorCode.CONFLICT, "子订单商品不存在");
        }

        List<AfterSale> completed = afterSaleMapper.selectList(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getSubOrderId, sub.getId())
                .eq(AfterSale::getStatus, AfterSaleStatus.COMPLETED));
        Map<Long, Integer> refundedQuantity = new HashMap<>();
        BigDecimal alreadyRefunded = BigDecimal.ZERO;
        if (!completed.isEmpty()) {
            List<Long> ids = completed.stream().map(AfterSale::getId).toList();
            List<AfterSaleItem> completedItems = afterSaleItemMapper.selectList(
                    new LambdaQueryWrapper<AfterSaleItem>().in(AfterSaleItem::getAfterSaleId, ids));
            for (AfterSaleItem item : completedItems) {
                refundedQuantity.merge(item.getOrderItemId(), item.getQuantity(), Integer::sum);
            }
            for (AfterSale sale : completed) {
                alreadyRefunded = alreadyRefunded.add(sale.getRefundAmount() == null
                        ? BigDecimal.ZERO : sale.getRefundAmount());
            }
        }
        BigDecimal maxRefundable = sub.getPayAmount().subtract(alreadyRefunded).max(BigDecimal.ZERO);
        if (maxRefundable.compareTo(new BigDecimal("0.01")) < 0) {
            throw new BizException(ErrorCode.CONFLICT, "该子订单已无可退款金额");
        }

        BigDecimal productAmount = BigDecimal.ZERO;
        List<AfterSaleItem> items = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (AfterSaleItemDTO requestItem : dto.getItems()) {
            OrderItem orderItem = itemMap.get(requestItem.getOrderItemId());
            if (orderItem == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "售后商品不属于该子订单");
            }
            if (!seen.add(orderItem.getId())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "售后商品重复");
            }
            int refunded = refundedQuantity.getOrDefault(orderItem.getId(), 0);
            int maxQuantity = orderItem.getQuantity() - refunded;
            if (maxQuantity <= 0) {
                throw new BizException(ErrorCode.CONFLICT, "该商品已全部退款");
            }
            if (requestItem.getQuantity() > maxQuantity) {
                throw new BizException(ErrorCode.BAD_REQUEST, "退货数量超过可退数量");
            }
            BigDecimal lineAmount = orderItem.getPrice()
                    .multiply(BigDecimal.valueOf(requestItem.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            productAmount = productAmount.add(lineAmount);

            AfterSaleItem item = new AfterSaleItem();
            item.setOrderItemId(orderItem.getId());
            item.setSkuId(orderItem.getSkuId());
            item.setProductName(orderItem.getProductName());
            item.setSkuSpec(orderItem.getSkuSpec());
            item.setProductImage(orderItem.getProductImage());
            item.setPrice(orderItem.getPrice());
            item.setQuantity(requestItem.getQuantity());
            item.setRefundAmount(lineAmount);
            item.setCreateTime(LocalDateTime.now());
            items.add(item);
        }

        boolean allRemaining = true;
        for (OrderItem orderItem : itemMap.values()) {
            int refunded = refundedQuantity.getOrDefault(orderItem.getId(), 0);
            int selected = items.stream()
                    .filter(item -> item.getOrderItemId().equals(orderItem.getId()))
                    .mapToInt(AfterSaleItem::getQuantity)
                    .sum();
            if (refunded + selected < orderItem.getQuantity()) {
                allRemaining = false;
                break;
            }
        }
        BigDecimal refundAmount = allRemaining ? maxRefundable : productAmount.min(maxRefundable);
        if (refundAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "退款金额必须大于 0");
        }
        allocateRefund(items, productAmount, refundAmount);

        LocalDateTime now = LocalDateTime.now();
        AfterSale afterSale = new AfterSale();
        afterSale.setAfterSaleNo(orderService.generateAfterSaleNo());
        afterSale.setMainOrderId(main.getId());
        afterSale.setSubOrderId(sub.getId());
        afterSale.setOrderNo(main.getOrderNo());
        afterSale.setSubOrderNo(sub.getSubOrderNo());
        afterSale.setMemberId(memberId);
        afterSale.setMerchantId(sub.getMerchantId());
        afterSale.setStoreId(sub.getStoreId());
        afterSale.setStoreName(resolveStoreName(sub));
        afterSale.setType(type);
        afterSale.setStatus(AfterSaleStatus.PENDING_MERCHANT);
        afterSale.setReason(dto.getReason());
        afterSale.setDescription(dto.getDescription());
        afterSale.setImages(writeImages(dto.getImages()));
        afterSale.setRefundAmount(refundAmount);
        afterSale.setCreateTime(now);
        afterSale.setUpdateTime(now);
        afterSaleMapper.insert(afterSale);

        for (AfterSaleItem item : items) {
            item.setAfterSaleId(afterSale.getId());
            afterSaleItemMapper.insert(item);
        }
        afterSaleLogService.log(afterSale.getId(), "MEMBER", memberId, "APPLY",
                null, AfterSaleStatus.PENDING_MERCHANT, dto.getReason());
        notificationService.notifyMerchant(afterSale.getMerchantId(), "AFTER_SALE_APPLY", "新的售后申请",
                "订单 " + afterSale.getSubOrderNo() + " 收到售后申请（" + afterSale.getAfterSaleNo()
                        + "，¥" + refundAmount + "），请及时处理。",
                "AFTER_SALE", afterSale.getAfterSaleNo(), "apply:" + afterSale.getAfterSaleNo());
        return afterSale.getAfterSaleNo();
    }

    /**
     * 平台强制关闭已支付未发货子订单：创建退款中的售后单，随后由 RefundService 执行渠道退款。
     */
    @Transactional
    public Long createPlatformForceClose(OrderMain main, OrderSub sub, List<OrderItem> orderItems,
                                         BigDecimal refundAmount, String description) {
        LocalDateTime now = LocalDateTime.now();
        AfterSale afterSale = new AfterSale();
        afterSale.setAfterSaleNo(orderService.generateAfterSaleNo());
        afterSale.setMainOrderId(main.getId());
        afterSale.setSubOrderId(sub.getId());
        afterSale.setOrderNo(main.getOrderNo());
        afterSale.setSubOrderNo(sub.getSubOrderNo());
        afterSale.setMemberId(main.getMemberId());
        afterSale.setMerchantId(sub.getMerchantId());
        afterSale.setStoreId(sub.getStoreId());
        afterSale.setStoreName(resolveStoreName(sub));
        afterSale.setType(AfterSaleStatus.TYPE_REFUND_ONLY);
        afterSale.setStatus(AfterSaleStatus.REFUNDING);
        afterSale.setReason(AfterSaleStatus.REASON_PLATFORM_FORCE_CLOSE);
        afterSale.setDescription(description);
        afterSale.setRefundAmount(refundAmount);
        afterSale.setPlatformRemark("平台强制关闭订单退款");
        afterSale.setPlatformAuditTime(now);
        afterSale.setCreateTime(now);
        afterSale.setUpdateTime(now);
        afterSaleMapper.insert(afterSale);

        for (OrderItem orderItem : orderItems) {
            AfterSaleItem item = new AfterSaleItem();
            item.setAfterSaleId(afterSale.getId());
            item.setOrderItemId(orderItem.getId());
            item.setSkuId(orderItem.getSkuId());
            item.setProductName(orderItem.getProductName());
            item.setSkuSpec(orderItem.getSkuSpec());
            item.setProductImage(orderItem.getProductImage());
            item.setPrice(orderItem.getPrice());
            item.setQuantity(orderItem.getQuantity());
            item.setRefundAmount(orderItem.getPrice()
                    .multiply(BigDecimal.valueOf(orderItem.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP));
            item.setCreateTime(now);
            afterSaleItemMapper.insert(item);
        }
        afterSaleLogService.log(afterSale.getId(), "PLATFORM", null, "PLATFORM_FORCE_CLOSE",
                null, AfterSaleStatus.REFUNDING, description);
        return afterSale.getId();
    }

    public PageResult<AfterSaleListVO> pageForMember(Long memberId, String status, PageQuery pageQuery) {
        LambdaQueryWrapper<AfterSale> wrapper = new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getMemberId, memberId);
        if (StringUtils.hasText(status)) {
            wrapper.eq(AfterSale::getStatus, status);
        }
        wrapper.orderByDesc(AfterSale::getCreateTime);
        return toPage(afterSaleMapper.selectPage(new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize()), wrapper));
    }

    public AfterSaleDetailVO detailForMember(Long memberId, String afterSaleNo) {
        return toDetailVO(requireMember(memberId, afterSaleNo));
    }

    public void cancel(Long memberId, String afterSaleNo) {
        AfterSale afterSale = requireMember(memberId, afterSaleNo);
        if (!CANCELABLE.contains(afterSale.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前售后状态不能取消");
        }
        int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .in(AfterSale::getStatus, CANCELABLE)
                .set(AfterSale::getStatus, AfterSaleStatus.CANCELLED)
                .set(AfterSale::getCancelTime, LocalDateTime.now()));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "售后状态已变化，取消失败");
        }
        afterSaleLogService.log(afterSale.getId(), "MEMBER", memberId, "CANCEL",
                afterSale.getStatus(), AfterSaleStatus.CANCELLED, null);
    }

    public void submitReturn(Long memberId, String afterSaleNo, AfterSaleReturnDTO dto) {
        AfterSale afterSale = requireMember(memberId, afterSaleNo);
        if (!AfterSaleStatus.WAIT_BUYER_RETURN.equals(afterSale.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前售后状态不能填写退货物流");
        }
        int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .eq(AfterSale::getStatus, AfterSaleStatus.WAIT_BUYER_RETURN)
                .set(AfterSale::getStatus, AfterSaleStatus.BUYER_RETURNED)
                .set(AfterSale::getReturnLogisticsCompany, dto.getLogisticsCompany())
                .set(AfterSale::getReturnLogisticsNo, dto.getLogisticsNo())
                .set(AfterSale::getReturnTime, LocalDateTime.now()));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "售后状态已变化，提交退货失败");
        }
        afterSaleLogService.log(afterSale.getId(), "MEMBER", memberId, "SUBMIT_RETURN",
                AfterSaleStatus.WAIT_BUYER_RETURN, AfterSaleStatus.BUYER_RETURNED,
                dto.getLogisticsCompany() + " " + dto.getLogisticsNo());
    }

    public void requestArbitration(Long memberId, String afterSaleNo, String remark) {
        AfterSale afterSale = requireMember(memberId, afterSaleNo);
        if (!AfterSaleStatus.MERCHANT_REJECTED.equals(afterSale.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "只有商家拒绝的售后才能申请平台介入");
        }
        int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .eq(AfterSale::getStatus, AfterSaleStatus.MERCHANT_REJECTED)
                .set(AfterSale::getStatus, AfterSaleStatus.PLATFORM_PENDING));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "售后状态已变化，申请平台介入失败");
        }
        afterSaleLogService.log(afterSale.getId(), "MEMBER", memberId, "REQUEST_ARBITRATION",
                AfterSaleStatus.MERCHANT_REJECTED, AfterSaleStatus.PLATFORM_PENDING, remark);
        notificationService.notifyPlatform("AFTER_SALE_ARBITRATE", "售后待平台裁决",
                "买家已申请平台介入售后单 " + afterSale.getAfterSaleNo() + "，请尽快裁决。",
                "AFTER_SALE", afterSale.getAfterSaleNo(), "arbitrate:" + afterSale.getAfterSaleNo());
    }

    public PageResult<AfterSaleListVO> pageForMerchant(Long merchantUserId, String status,
                                                       String keyword, PageQuery pageQuery) {
        Long merchantId = merchantAccessPort.requireActiveUser(merchantUserId).getMerchantId();
        LambdaQueryWrapper<AfterSale> wrapper = new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getMerchantId, merchantId);
        if (StringUtils.hasText(status)) {
            wrapper.eq(AfterSale::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(AfterSale::getAfterSaleNo, keyword)
                    .or().like(AfterSale::getSubOrderNo, keyword)
                    .or().like(AfterSale::getOrderNo, keyword));
        }
        wrapper.orderByDesc(AfterSale::getCreateTime);
        return toPage(afterSaleMapper.selectPage(new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize()), wrapper));
    }

    public AfterSaleDetailVO detailForMerchant(Long merchantUserId, String afterSaleNo) {
        return toDetailVO(requireMerchant(merchantUserId, afterSaleNo));
    }

    public void approve(Long merchantUserId, String afterSaleNo, AfterSaleAuditDTO dto) {
        AfterSale afterSale = requireMerchant(merchantUserId, afterSaleNo);
        if (!AfterSaleStatus.PENDING_MERCHANT.equals(afterSale.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前售后状态不能审核");
        }
        String toStatus = AfterSaleStatus.TYPE_REFUND_ONLY.equals(afterSale.getType())
                ? AfterSaleStatus.REFUNDING : AfterSaleStatus.WAIT_BUYER_RETURN;
        int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .eq(AfterSale::getStatus, AfterSaleStatus.PENDING_MERCHANT)
                .set(AfterSale::getStatus, toStatus)
                .set(AfterSale::getMerchantRemark, dto == null ? null : dto.getRemark())
                .set(AfterSale::getMerchantAuditTime, LocalDateTime.now()));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "售后状态已变化，审核失败");
        }
        afterSaleLogService.log(afterSale.getId(), "MERCHANT", merchantUserId, "APPROVE",
                AfterSaleStatus.PENDING_MERCHANT, toStatus, dto == null ? null : dto.getRemark());
        if (AfterSaleStatus.REFUNDING.equals(toStatus) && !refundService.refund(afterSale.getId())) {
            throw new BizException(ErrorCode.CONFLICT, "退款失败，请稍后重试");
        }
        String content = AfterSaleStatus.REFUNDING.equals(toStatus)
                ? "商家已同意售后单 " + afterSale.getAfterSaleNo() + "，退款将原路退回。"
                : "商家已同意售后单 " + afterSale.getAfterSaleNo() + "，请寄回商品并填写退货物流。";
        notificationService.notifyMember(afterSale.getMemberId(), "AFTER_SALE_AUDIT", "商家已同意售后",
                content, "AFTER_SALE", afterSale.getAfterSaleNo(), "approve:" + afterSale.getAfterSaleNo() + ":" + toStatus);
    }

    public void reject(Long merchantUserId, String afterSaleNo, AfterSaleAuditDTO dto) {
        AfterSale afterSale = requireMerchant(merchantUserId, afterSaleNo);
        if (!AfterSaleStatus.PENDING_MERCHANT.equals(afterSale.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前售后状态不能拒绝");
        }
        String remark = dto == null ? null : dto.getRemark();
        if (!StringUtils.hasText(remark)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请填写拒绝原因");
        }
        int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .eq(AfterSale::getStatus, AfterSaleStatus.PENDING_MERCHANT)
                .set(AfterSale::getStatus, AfterSaleStatus.MERCHANT_REJECTED)
                .set(AfterSale::getMerchantRemark, remark)
                .set(AfterSale::getMerchantAuditTime, LocalDateTime.now()));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "售后状态已变化，拒绝失败");
        }
        afterSaleLogService.log(afterSale.getId(), "MERCHANT", merchantUserId, "REJECT",
                AfterSaleStatus.PENDING_MERCHANT, AfterSaleStatus.MERCHANT_REJECTED, remark);
        notificationService.notifyMember(afterSale.getMemberId(), "AFTER_SALE_AUDIT", "商家已拒绝售后",
                "售后单 " + afterSale.getAfterSaleNo() + " 被商家拒绝：" + remark + "。如不认可可申请平台介入。",
                "AFTER_SALE", afterSale.getAfterSaleNo(), "reject:" + afterSale.getAfterSaleNo());
    }

    public void confirmReceipt(Long merchantUserId, String afterSaleNo, AfterSaleAuditDTO dto) {
        AfterSale afterSale = requireMerchant(merchantUserId, afterSaleNo);
        if (!AfterSaleStatus.BUYER_RETURNED.equals(afterSale.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前售后状态不能确认收货");
        }
        int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .eq(AfterSale::getStatus, AfterSaleStatus.BUYER_RETURNED)
                .set(AfterSale::getStatus, AfterSaleStatus.REFUNDING)
                .set(AfterSale::getReceiveTime, LocalDateTime.now())
                .set(AfterSale::getMerchantRemark, dto == null ? null : dto.getRemark()));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "售后状态已变化，确认收货失败");
        }
        afterSaleLogService.log(afterSale.getId(), "MERCHANT", merchantUserId, "CONFIRM_RECEIPT",
                AfterSaleStatus.BUYER_RETURNED, AfterSaleStatus.REFUNDING,
                dto == null ? null : dto.getRemark());
        if (!refundService.refund(afterSale.getId())) {
            throw new BizException(ErrorCode.CONFLICT, "退款失败，请稍后重试");
        }
    }

    /**
     * 商家超时未处理，系统自动同意：仅退款直接进入退款，退货退款转待买家退货。
     * 状态流转带条件更新，保证与商家操作并发时幂等。
     *
     * @return true 表示本次完成了自动同意（仅退款还需退款成功）；false 表示状态已变化或无需处理
     */
    public boolean autoApproveTimeout(Long afterSaleId) {
        AfterSale afterSale = afterSaleMapper.selectById(afterSaleId);
        if (afterSale == null || !AfterSaleStatus.PENDING_MERCHANT.equals(afterSale.getStatus())) {
            return false;
        }
        String toStatus = AfterSaleStatus.TYPE_REFUND_ONLY.equals(afterSale.getType())
                ? AfterSaleStatus.REFUNDING : AfterSaleStatus.WAIT_BUYER_RETURN;
        String remark = "商家超时未处理，系统自动同意";
        int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .eq(AfterSale::getStatus, AfterSaleStatus.PENDING_MERCHANT)
                .set(AfterSale::getStatus, toStatus)
                .set(AfterSale::getMerchantRemark, remark)
                .set(AfterSale::getMerchantAuditTime, LocalDateTime.now()));
        if (updated == 0) {
            return false;
        }
        afterSaleLogService.log(afterSale.getId(), "SYSTEM", null, "AUTO_APPROVE_TIMEOUT",
                AfterSaleStatus.PENDING_MERCHANT, toStatus, remark);
        if (AfterSaleStatus.REFUNDING.equals(toStatus)) {
            return refundService.refund(afterSale.getId());
        }
        return true;
    }

    public PageResult<AfterSaleListVO> pageForPlatform(String status, String keyword, PageQuery pageQuery) {
        LambdaQueryWrapper<AfterSale> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(AfterSale::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(AfterSale::getAfterSaleNo, keyword)
                    .or().like(AfterSale::getSubOrderNo, keyword)
                    .or().like(AfterSale::getOrderNo, keyword));
        }
        // 平台队列按「最新状态时间」倒序：新提交介入的老售后单也应排在最前。
        wrapper.orderByDesc(AfterSale::getUpdateTime).orderByDesc(AfterSale::getCreateTime);
        return toPage(afterSaleMapper.selectPage(new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize()), wrapper));
    }

    public AfterSaleDetailVO detailForPlatform(String afterSaleNo) {
        return toDetailVO(getByNo(afterSaleNo));
    }

    public void arbitrate(Long platformUserId, String afterSaleNo, AfterSaleArbitrateDTO dto) {
        AfterSale afterSale = getByNo(afterSaleNo);
        if (!AfterSaleStatus.PLATFORM_PENDING.equals(afterSale.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前售后状态不能仲裁");
        }
        String action = dto.getAction().trim().toUpperCase();
        if ("REJECT".equals(action)) {
            int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                    .eq(AfterSale::getId, afterSale.getId())
                    .eq(AfterSale::getStatus, AfterSaleStatus.PLATFORM_PENDING)
                    .set(AfterSale::getStatus, AfterSaleStatus.PLATFORM_REJECTED)
                    .set(AfterSale::getPlatformRemark, dto.getRemark())
                    .set(AfterSale::getPlatformAuditTime, LocalDateTime.now()));
            if (updated == 0) {
                throw new BizException(ErrorCode.CONFLICT, "售后状态已变化，仲裁失败");
            }
            afterSaleLogService.log(afterSale.getId(), "PLATFORM", platformUserId, "ARBITRATE_REJECT",
                    AfterSaleStatus.PLATFORM_PENDING, AfterSaleStatus.PLATFORM_REJECTED, dto.getRemark());
            metrics.afterSaleArbitrate("REJECT");
            notificationService.notifyMember(afterSale.getMemberId(), "AFTER_SALE_ARBITRATE", "平台已裁决售后",
                    "售后单 " + afterSale.getAfterSaleNo() + " 平台裁决：驳回（" + dto.getRemark() + "）。",
                    "AFTER_SALE", afterSale.getAfterSaleNo(), "arbitrate-reject:" + afterSale.getAfterSaleNo());
            notificationService.notifyMerchant(afterSale.getMerchantId(), "AFTER_SALE_ARBITRATE", "平台已裁决售后",
                    "售后单 " + afterSale.getAfterSaleNo() + " 平台裁决：驳回（" + dto.getRemark() + "）。",
                    "AFTER_SALE", afterSale.getAfterSaleNo(), "arbitrate-reject:" + afterSale.getAfterSaleNo());
            return;
        }
        if (!"APPROVE".equals(action)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仲裁结果只能是 APPROVE 或 REJECT");
        }
        int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .eq(AfterSale::getStatus, AfterSaleStatus.PLATFORM_PENDING)
                .set(AfterSale::getStatus, AfterSaleStatus.REFUNDING)
                .set(AfterSale::getPlatformRemark, dto.getRemark())
                .set(AfterSale::getPlatformAuditTime, LocalDateTime.now()));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "售后状态已变化，仲裁失败");
        }
        afterSaleLogService.log(afterSale.getId(), "PLATFORM", platformUserId, "ARBITRATE_APPROVE",
                AfterSaleStatus.PLATFORM_PENDING, AfterSaleStatus.REFUNDING, dto.getRemark());
        if (!refundService.refund(afterSale.getId())) {
            throw new BizException(ErrorCode.CONFLICT, "退款失败，可稍后重试");
        }
        metrics.afterSaleArbitrate("APPROVE");
        notificationService.notifyMember(afterSale.getMemberId(), "AFTER_SALE_ARBITRATE", "平台已裁决售后",
                "售后单 " + afterSale.getAfterSaleNo() + " 平台裁决：支持退款，退款将原路退回。",
                "AFTER_SALE", afterSale.getAfterSaleNo(), "arbitrate-approve:" + afterSale.getAfterSaleNo());
        notificationService.notifyMerchant(afterSale.getMerchantId(), "AFTER_SALE_ARBITRATE", "平台已裁决售后",
                "售后单 " + afterSale.getAfterSaleNo() + " 平台裁决：支持买家退款。",
                "AFTER_SALE", afterSale.getAfterSaleNo(), "arbitrate-approve:" + afterSale.getAfterSaleNo());
    }

    public void retryRefund(Long platformUserId, String afterSaleNo) {
        AfterSale afterSale = getByNo(afterSaleNo);
        if (!AfterSaleStatus.REFUND_FAILED.equals(afterSale.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "只有退款失败的售后可以重试");
        }
        int updated = afterSaleMapper.update(null, new LambdaUpdateWrapper<AfterSale>()
                .eq(AfterSale::getId, afterSale.getId())
                .eq(AfterSale::getStatus, AfterSaleStatus.REFUND_FAILED)
                .set(AfterSale::getStatus, AfterSaleStatus.REFUNDING));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "售后状态已变化，重试失败");
        }
        afterSaleLogService.log(afterSale.getId(), "PLATFORM", platformUserId, "RETRY_REFUND",
                AfterSaleStatus.REFUND_FAILED, AfterSaleStatus.REFUNDING, null);
        if (!refundService.refund(afterSale.getId())) {
            throw new BizException(ErrorCode.CONFLICT, "退款仍未成功，请检查退款记录");
        }
    }

    private AfterSale requireMember(Long memberId, String afterSaleNo) {
        AfterSale afterSale = getByNo(afterSaleNo);
        if (!memberId.equals(afterSale.getMemberId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "售后单不存在");
        }
        return afterSale;
    }

    private AfterSale requireMerchant(Long merchantUserId, String afterSaleNo) {
        AfterSale afterSale = getByNo(afterSaleNo);
        Long merchantId = merchantAccessPort.requireActiveUser(merchantUserId).getMerchantId();
        if (!merchantId.equals(afterSale.getMerchantId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "售后单不存在");
        }
        return afterSale;
    }

    /**
     * Phase 3.6：订单快照优先；历史订单无快照时回查账户服务店铺名称。
     */
    private String resolveStoreName(OrderSub sub) {
        if (sub == null) {
            return null;
        }
        if (StringUtils.hasText(sub.getStoreName())) {
            return sub.getStoreName();
        }
        StoreInfo store = storeQueryPort.findStore(sub.getStoreId());
        return store == null ? null : store.getStoreName();
    }

    private AfterSale getByNo(String afterSaleNo) {
        AfterSale afterSale = afterSaleMapper.selectOne(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getAfterSaleNo, afterSaleNo));
        if (afterSale == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "售后单不存在");
        }
        return afterSale;
    }

    private PageResult<AfterSaleListVO> toPage(Page<AfterSale> result) {
        List<AfterSale> records = result.getRecords();
        // Phase 3.6：优先使用售后店铺名称快照，仅历史无快照数据回查账户服务
        Set<Long> storeIds = records.stream()
                .filter(item -> !StringUtils.hasText(item.getStoreName()))
                .map(AfterSale::getStoreId)
                .collect(Collectors.toSet());
        Map<Long, StoreInfo> storeMap = storeIds.isEmpty() ? Map.of() : storeQueryPort.findStores(storeIds);
        Set<Long> afterSaleIds = records.stream().map(AfterSale::getId).collect(Collectors.toSet());
        Map<Long, List<AfterSaleItem>> itemsBySale = afterSaleIds.isEmpty() ? Map.of()
                : afterSaleItemMapper.selectList(new LambdaQueryWrapper<AfterSaleItem>()
                        .in(AfterSaleItem::getAfterSaleId, afterSaleIds)
                        .orderByAsc(AfterSaleItem::getId)).stream()
                .collect(Collectors.groupingBy(AfterSaleItem::getAfterSaleId));
        AfterSaleSlaConfigService.Thresholds sla = afterSaleSlaConfigService.thresholds();
        List<AfterSaleListVO> list = records.stream()
                .map(afterSale -> toListVO(afterSale, storeMap, itemsBySale.getOrDefault(afterSale.getId(), List.of()), sla))
                .toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    private AfterSaleListVO toListVO(AfterSale afterSale, Map<Long, StoreInfo> storeMap,
                                     List<AfterSaleItem> items, AfterSaleSlaConfigService.Thresholds sla) {
        AfterSaleListVO vo = new AfterSaleListVO();
        fillListFields(vo, afterSale, storeMap, sla);
        vo.setItems(items.stream().map(this::toItemVO).toList());
        vo.setItemCount(sumQuantity(items));
        return vo;
    }

    private int sumQuantity(List<AfterSaleItem> items) {
        return items.stream()
                .mapToInt(item -> item.getQuantity() == null ? 0 : item.getQuantity())
                .sum();
    }

    private void fillListFields(AfterSaleListVO vo, AfterSale afterSale, Map<Long, StoreInfo> storeMap,
                                AfterSaleSlaConfigService.Thresholds sla) {
        vo.setAfterSaleNo(afterSale.getAfterSaleNo());
        vo.setOrderNo(afterSale.getOrderNo());
        vo.setSubOrderNo(afterSale.getSubOrderNo());
        vo.setType(afterSale.getType());
        vo.setStatus(afterSale.getStatus());
        vo.setReason(afterSale.getReason());
        vo.setRefundAmount(afterSale.getRefundAmount());
        vo.setMemberId(afterSale.getMemberId());
        vo.setMerchantId(afterSale.getMerchantId());
        vo.setStoreId(afterSale.getStoreId());
        StoreInfo store = storeMap.get(afterSale.getStoreId());
        vo.setStoreName(StringUtils.hasText(afterSale.getStoreName())
                ? afterSale.getStoreName() : (store == null ? null : store.getStoreName()));
        vo.setCreateTime(afterSale.getCreateTime());
        vo.setUpdateTime(afterSale.getUpdateTime());
        LocalDateTime latest = afterSale.getUpdateTime() == null
                ? afterSale.getCreateTime() : afterSale.getUpdateTime();
        vo.setLatestStatusTime(latest);
        vo.setMerchantAuditTime(afterSale.getMerchantAuditTime());
        vo.setPlatformAuditTime(afterSale.getPlatformAuditTime());
        applySla(vo, afterSale.getStatus(), latest, sla);
    }

    /**
     * SLA：待商家处理 / 待平台裁决 按最新状态时间计算等待小时数；
     * 阈值取 after_sale_sla_config（默认 ≥24h WARN，≥48h OVERDUE），由调用方按请求读取一次后传入。
     */
    private void applySla(AfterSaleListVO vo, String status, LocalDateTime latest,
                          AfterSaleSlaConfigService.Thresholds sla) {
        boolean pending = AfterSaleStatus.PENDING_MERCHANT.equals(status)
                || AfterSaleStatus.PLATFORM_PENDING.equals(status);
        if (!pending || latest == null) {
            vo.setPendingHours(null);
            vo.setSlaLevel("NORMAL");
            return;
        }
        long minutes = Duration.between(latest, LocalDateTime.now()).toMinutes();
        double hours = Math.max(0, minutes) / 60.0;
        double rounded = Math.round(hours * 10.0) / 10.0;
        vo.setPendingHours(rounded);
        int warnHours = sla.warnHours();
        int overdueHours = sla.overdueHours();
        if (rounded >= overdueHours) {
            vo.setSlaLevel("OVERDUE");
        } else if (rounded >= warnHours) {
            vo.setSlaLevel("WARN");
        } else {
            vo.setSlaLevel("NORMAL");
        }
    }

    private AfterSaleDetailVO toDetailVO(AfterSale afterSale) {
        Map<Long, StoreInfo> storeMap = new HashMap<>();
        if (!StringUtils.hasText(afterSale.getStoreName())) {
            StoreInfo store = storeQueryPort.findStore(afterSale.getStoreId());
            if (store != null) {
                storeMap.put(store.getId(), store);
            }
        }
        AfterSaleDetailVO vo = new AfterSaleDetailVO();
        fillListFields(vo, afterSale, storeMap, afterSaleSlaConfigService.thresholds());
        vo.setDescription(afterSale.getDescription());
        vo.setImages(parseImages(afterSale.getImages()));
        vo.setReturnLogisticsCompany(afterSale.getReturnLogisticsCompany());
        vo.setReturnLogisticsNo(afterSale.getReturnLogisticsNo());
        vo.setReturnTime(afterSale.getReturnTime());
        vo.setMerchantRemark(afterSale.getMerchantRemark());
        vo.setMerchantAuditTime(afterSale.getMerchantAuditTime());
        vo.setReceiveTime(afterSale.getReceiveTime());
        vo.setPlatformRemark(afterSale.getPlatformRemark());
        vo.setPlatformAuditTime(afterSale.getPlatformAuditTime());
        vo.setCompleteTime(afterSale.getCompleteTime());
        vo.setCancelTime(afterSale.getCancelTime());

        List<AfterSaleItem> items = afterSaleItemMapper.selectList(new LambdaQueryWrapper<AfterSaleItem>()
                .eq(AfterSaleItem::getAfterSaleId, afterSale.getId()));
        vo.setItems(items.stream().map(this::toItemVO).toList());
        vo.setItemCount(sumQuantity(items));
        List<AfterSaleLog> logs = afterSaleLogService.list(afterSale.getId());
        vo.setLogs(logs.stream().map(this::toLogVO).toList());

        RefundRecord refund = refundRecordMapper.selectOne(new LambdaQueryWrapper<RefundRecord>()
                .eq(RefundRecord::getAfterSaleId, afterSale.getId())
                .orderByDesc(RefundRecord::getId)
                .last("LIMIT 1"));
        vo.setRefund(refund == null ? null : toRefundVO(refund));
        return vo;
    }

    private AfterSaleItemVO toItemVO(AfterSaleItem item) {
        AfterSaleItemVO vo = new AfterSaleItemVO();
        vo.setOrderItemId(item.getOrderItemId());
        vo.setSkuId(item.getSkuId());
        vo.setProductName(item.getProductName());
        vo.setSkuSpec(item.getSkuSpec());
        vo.setProductImage(item.getProductImage());
        vo.setPrice(item.getPrice());
        vo.setQuantity(item.getQuantity());
        vo.setRefundAmount(item.getRefundAmount());
        return vo;
    }

    private AfterSaleLogVO toLogVO(AfterSaleLog log) {
        AfterSaleLogVO vo = new AfterSaleLogVO();
        vo.setOperatorType(log.getOperatorType());
        vo.setOperatorId(log.getOperatorId());
        vo.setAction(log.getAction());
        vo.setFromStatus(log.getFromStatus());
        vo.setToStatus(log.getToStatus());
        vo.setRemark(log.getRemark());
        vo.setCreateTime(log.getCreateTime());
        return vo;
    }

    private RefundRecordVO toRefundVO(RefundRecord record) {
        RefundRecordVO vo = new RefundRecordVO();
        vo.setRefundNo(record.getRefundNo());
        vo.setChannel(record.getChannel());
        vo.setAmount(record.getAmount());
        vo.setStatus(record.getStatus());
        vo.setExternalRefundNo(record.getExternalRefundNo());
        vo.setErrorMsg(record.getErrorMsg());
        vo.setRefundTime(record.getRefundTime());
        vo.setCreateTime(record.getCreateTime());
        return vo;
    }

    private void allocateRefund(List<AfterSaleItem> items, BigDecimal productAmount, BigDecimal refundAmount) {
        if (items.isEmpty()) {
            return;
        }
        if (productAmount.compareTo(refundAmount) == 0) {
            return;
        }
        BigDecimal allocated = BigDecimal.ZERO;
        for (int i = 0; i < items.size(); i++) {
            AfterSaleItem item = items.get(i);
            if (i == items.size() - 1) {
                item.setRefundAmount(refundAmount.subtract(allocated).setScale(2, RoundingMode.HALF_UP));
            } else if (productAmount.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal share = item.getRefundAmount().multiply(refundAmount)
                        .divide(productAmount, 2, RoundingMode.HALF_UP);
                item.setRefundAmount(share);
                allocated = allocated.add(share);
            }
        }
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
}
