package com.aolo.trade.commission.service;

import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.commission.entity.CommissionRecord;
import com.aolo.trade.commission.entity.CommissionRule;
import com.aolo.trade.commission.mapper.CommissionRecordMapper;
import com.aolo.trade.commission.mapper.CommissionRuleMapper;
import com.aolo.trade.commission.vo.CommissionRecordVO;
import com.aolo.trade.commission.vo.CommissionRuleVO;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 平台佣金规则与佣金记录服务。
 */
@Service
public class CommissionService {

    /** 未配置规则时默认 5%。 */
    private static final BigDecimal DEFAULT_RATE = new BigDecimal("0.0500");

    private final CommissionRuleMapper commissionRuleMapper;
    private final CommissionRecordMapper commissionRecordMapper;
    private final OrderSubMapper orderSubMapper;
    private final StoreMapper storeMapper;
    private final MerchantAccessService merchantAccessService;

    public CommissionService(CommissionRuleMapper commissionRuleMapper,
                             CommissionRecordMapper commissionRecordMapper,
                             OrderSubMapper orderSubMapper,
                             StoreMapper storeMapper,
                             MerchantAccessService merchantAccessService) {
        this.commissionRuleMapper = commissionRuleMapper;
        this.commissionRecordMapper = commissionRecordMapper;
        this.orderSubMapper = orderSubMapper;
        this.storeMapper = storeMapper;
        this.merchantAccessService = merchantAccessService;
    }

    public CommissionRuleVO getRule() {
        CommissionRule rule = currentRule();
        return rule == null ? CommissionRuleVO.defaultRule(DEFAULT_RATE) : CommissionRuleVO.from(rule);
    }

    @Transactional
    public CommissionRuleVO updateRule(BigDecimal rate) {
        BigDecimal normalized = rate.setScale(4, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now();
        CommissionRule rule = currentRule();
        if (rule == null) {
            rule = new CommissionRule();
            rule.setRate(normalized);
            rule.setStatus("NORMAL");
            rule.setEffectiveTime(now);
            commissionRuleMapper.insert(rule);
        } else {
            rule.setRate(normalized);
            rule.setEffectiveTime(now);
            commissionRuleMapper.updateById(rule);
        }
        return CommissionRuleVO.from(rule);
    }

    /**
     * 支付成功后按子订单生成佣金记录，已存在则跳过。
     */
    @Transactional
    public void createRecordsForOrder(Long mainOrderId) {
        BigDecimal rate = currentRate();
        List<OrderSub> subs = orderSubMapper.selectList(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMainOrderId, mainOrderId));
        for (OrderSub sub : subs) {
            Long exists = commissionRecordMapper.selectCount(new LambdaQueryWrapper<CommissionRecord>()
                    .eq(CommissionRecord::getOrderSubId, sub.getId()));
            if (exists != null && exists > 0) {
                continue;
            }
            BigDecimal orderAmount = sub.getPayAmount() == null ? BigDecimal.ZERO : sub.getPayAmount();
            CommissionRecord record = new CommissionRecord();
            record.setOrderSubId(sub.getId());
            record.setMerchantId(sub.getMerchantId());
            record.setStoreId(sub.getStoreId());
            record.setOrderAmount(orderAmount);
            record.setRate(rate);
            record.setCommissionAmount(orderAmount.multiply(rate).setScale(2, RoundingMode.HALF_UP));
            record.setStatus("PENDING");
            commissionRecordMapper.insert(record);
        }
    }

    public PageResult<CommissionRecordVO> pageForMerchant(Long merchantUserId, String status, PageQuery pageQuery) {
        Long merchantId = resolveMerchantId(merchantUserId);
        Page<CommissionRecord> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<CommissionRecord> wrapper = new LambdaQueryWrapper<CommissionRecord>()
                .eq(CommissionRecord::getMerchantId, merchantId);
        if (status != null && !status.isBlank()) {
            wrapper.eq(CommissionRecord::getStatus, status);
        }
        wrapper.orderByDesc(CommissionRecord::getCreateTime);
        return toPage(commissionRecordMapper.selectPage(page, wrapper));
    }

    public PageResult<CommissionRecordVO> pageForPlatform(String status, Long merchantId, PageQuery pageQuery) {
        Page<CommissionRecord> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<CommissionRecord> wrapper = new LambdaQueryWrapper<CommissionRecord>();
        if (status != null && !status.isBlank()) {
            wrapper.eq(CommissionRecord::getStatus, status);
        }
        if (merchantId != null) {
            wrapper.eq(CommissionRecord::getMerchantId, merchantId);
        }
        wrapper.orderByDesc(CommissionRecord::getCreateTime);
        return toPage(commissionRecordMapper.selectPage(page, wrapper));
    }

    @Transactional
    public void settle(Long id) {
        CommissionRecord record = commissionRecordMapper.selectById(id);
        if (record == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "佣金记录不存在");
        }
        int updated = commissionRecordMapper.update(null, new LambdaUpdateWrapper<CommissionRecord>()
                .eq(CommissionRecord::getId, id)
                .eq(CommissionRecord::getStatus, "PENDING")
                .set(CommissionRecord::getStatus, "SETTLED")
                .set(CommissionRecord::getSettleTime, LocalDateTime.now()));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "佣金记录已结算或状态不允许");
        }
    }

    private CommissionRule currentRule() {
        return commissionRuleMapper.selectOne(new LambdaQueryWrapper<CommissionRule>()
                .eq(CommissionRule::getStatus, "NORMAL")
                .orderByDesc(CommissionRule::getId)
                .last("LIMIT 1"));
    }

    private BigDecimal currentRate() {
        CommissionRule rule = currentRule();
        return rule == null || rule.getRate() == null ? DEFAULT_RATE : rule.getRate();
    }

    private Long resolveMerchantId(Long merchantUserId) {
        return merchantAccessService.requireActiveUser(merchantUserId).getMerchantId();
    }

    private PageResult<CommissionRecordVO> toPage(Page<CommissionRecord> result) {
        List<CommissionRecord> records = result.getRecords();
        Set<Long> subIds = records.stream().map(CommissionRecord::getOrderSubId).collect(Collectors.toSet());
        Set<Long> storeIds = records.stream().map(CommissionRecord::getStoreId).collect(Collectors.toSet());
        Map<Long, OrderSub> subMap = subIds.isEmpty() ? Map.of()
                : orderSubMapper.selectBatchIds(subIds).stream()
                .collect(Collectors.toMap(OrderSub::getId, Function.identity()));
        Map<Long, Store> storeMap = storeIds.isEmpty() ? Map.of()
                : storeMapper.selectBatchIds(storeIds).stream()
                .collect(Collectors.toMap(Store::getId, Function.identity()));
        List<CommissionRecordVO> list = records.stream()
                .map(record -> toVO(record, subMap, storeMap))
                .toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    private CommissionRecordVO toVO(CommissionRecord record, Map<Long, OrderSub> subMap, Map<Long, Store> storeMap) {
        CommissionRecordVO vo = new CommissionRecordVO();
        vo.setId(record.getId());
        vo.setOrderSubId(record.getOrderSubId());
        OrderSub sub = subMap.get(record.getOrderSubId());
        vo.setOrderSubNo(sub == null ? null : sub.getSubOrderNo());
        vo.setMerchantId(record.getMerchantId());
        vo.setStoreId(record.getStoreId());
        Store store = storeMap.get(record.getStoreId());
        vo.setStoreName(store == null ? null : store.getStoreName());
        vo.setOrderAmount(record.getOrderAmount());
        vo.setRate(record.getRate());
        vo.setCommissionAmount(record.getCommissionAmount());
        vo.setStatus(record.getStatus());
        vo.setSettleTime(record.getSettleTime());
        vo.setCreateTime(record.getCreateTime());
        return vo;
    }
}
