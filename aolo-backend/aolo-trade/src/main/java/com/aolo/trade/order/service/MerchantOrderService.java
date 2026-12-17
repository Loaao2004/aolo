package com.aolo.trade.order.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.aftersale.constant.AfterSaleStatus;
import com.aolo.trade.aftersale.entity.AfterSale;
import com.aolo.trade.aftersale.mapper.AfterSaleMapper;
import com.aolo.trade.order.dto.OrderShipDTO;
import com.aolo.trade.order.entity.OrderItem;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.mapper.OrderItemMapper;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.aolo.trade.order.vo.MerchantOrderVO;
import com.aolo.trade.order.vo.OrderItemVO;
import com.aolo.trade.port.MerchantAccessPort;
import com.aolo.trade.port.StoreQueryPort;
import com.aolo.trade.port.dto.StoreInfo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 商家订单服务。
 */
@Service
public class MerchantOrderService {

    private final OrderSubMapper orderSubMapper;
    private final OrderMainMapper orderMainMapper;
    private final OrderItemMapper orderItemMapper;
    private final StoreQueryPort storeQueryPort;
    private final MerchantAccessPort merchantAccessPort;
    private final AfterSaleMapper afterSaleMapper;

    public MerchantOrderService(OrderSubMapper orderSubMapper,
                                OrderMainMapper orderMainMapper,
                                OrderItemMapper orderItemMapper,
                                StoreQueryPort storeQueryPort,
                                MerchantAccessPort merchantAccessPort,
                                AfterSaleMapper afterSaleMapper) {
        this.orderSubMapper = orderSubMapper;
        this.orderMainMapper = orderMainMapper;
        this.orderItemMapper = orderItemMapper;
        this.storeQueryPort = storeQueryPort;
        this.merchantAccessPort = merchantAccessPort;
        this.afterSaleMapper = afterSaleMapper;
    }

    public PageResult<MerchantOrderVO> page(Long merchantUserId, String status, String keyword, PageQuery pageQuery) {
        Long merchantId = getMerchantId(merchantUserId);
        Page<OrderSub> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<OrderSub> wrapper = new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMerchantId, merchantId);
        if (StringUtils.hasText(status)) {
            wrapper.eq(OrderSub::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.like(OrderSub::getSubOrderNo, keyword);
        }
        wrapper.orderByDesc(OrderSub::getCreateTime);

        Page<OrderSub> result = orderSubMapper.selectPage(page, wrapper);
        List<MerchantOrderVO> list = toVOs(result.getRecords());
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    public MerchantOrderVO detail(Long merchantUserId, String subOrderNo) {
        Long merchantId = getMerchantId(merchantUserId);
        return toVO(getSubOrder(merchantId, subOrderNo));
    }

    @Transactional
    public void ship(Long merchantUserId, String subOrderNo, OrderShipDTO dto) {
        Long merchantId = getMerchantId(merchantUserId);
        OrderSub sub = getSubOrder(merchantId, subOrderNo);
        Long activeAfterSales = afterSaleMapper.selectCount(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getSubOrderId, sub.getId())
                .in(AfterSale::getStatus, AfterSaleStatus.ACTIVE_STATUSES));
        if (activeAfterSales != null && activeAfterSales > 0) {
            throw new BizException(ErrorCode.CONFLICT, "该子订单存在进行中的售后，不能发货");
        }
        if (!"TO_SHIP".equals(sub.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前子订单不能发货");
        }
        OrderMain main = orderMainMapper.selectById(sub.getMainOrderId());
        if (main == null || !"PAID".equals(main.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "主订单未支付，不能发货");
        }

        int updated = orderSubMapper.update(null, new LambdaUpdateWrapper<OrderSub>()
                .eq(OrderSub::getId, sub.getId())
                .eq(OrderSub::getStatus, "TO_SHIP")
                .set(OrderSub::getStatus, "SHIPPED")
                .set(OrderSub::getLogisticsCompany, dto.getLogisticsCompany())
                .set(OrderSub::getLogisticsNo, dto.getLogisticsNo())
                .set(OrderSub::getShipTime, LocalDateTime.now()));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "订单状态已变化，发货失败");
        }
    }

    private OrderSub getSubOrder(Long merchantId, String subOrderNo) {
        OrderSub sub = orderSubMapper.selectOne(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getSubOrderNo, subOrderNo)
                .eq(OrderSub::getMerchantId, merchantId));
        if (sub == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "子订单不存在");
        }
        return sub;
    }

    private Long getMerchantId(Long merchantUserId) {
        return merchantAccessPort.requireActiveUser(merchantUserId).getMerchantId();
    }

    private List<MerchantOrderVO> toVOs(List<OrderSub> subs) {
        if (subs.isEmpty()) {
            return List.of();
        }
        Set<Long> mainIds = subs.stream().map(OrderSub::getMainOrderId).collect(Collectors.toSet());
        // Phase 3.6：优先使用订单店铺名称快照，仅历史无快照数据回查账户服务
        Set<Long> storeIds = subs.stream()
                .filter(sub -> !StringUtils.hasText(sub.getStoreName()))
                .map(OrderSub::getStoreId)
                .collect(Collectors.toSet());
        Set<Long> subIds = subs.stream().map(OrderSub::getId).collect(Collectors.toSet());
        Map<Long, OrderMain> mainMap = orderMainMapper.selectBatchIds(mainIds).stream()
                .collect(Collectors.toMap(OrderMain::getId, Function.identity()));
        Map<Long, StoreInfo> storeMap = storeIds.isEmpty() ? Map.of() : storeQueryPort.findStores(storeIds);
        Map<Long, List<OrderItem>> itemsBySub = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                        .in(OrderItem::getOrderSubId, subIds)
                        .orderByAsc(OrderItem::getId)).stream()
                .collect(Collectors.groupingBy(OrderItem::getOrderSubId));
        Map<Long, AfterSale> activeAfterSales = latestActiveAfterSales(subIds);
        return subs.stream()
                .map(sub -> toVO(sub, mainMap.get(sub.getMainOrderId()), storeMap.get(sub.getStoreId()),
                        itemsBySub.getOrDefault(sub.getId(), List.of()), activeAfterSales.get(sub.getId())))
                .toList();
    }

    private MerchantOrderVO toVO(OrderSub sub) {
        return toVO(sub,
                orderMainMapper.selectById(sub.getMainOrderId()),
                StringUtils.hasText(sub.getStoreName()) ? null : storeQueryPort.findStore(sub.getStoreId()),
                orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                        .eq(OrderItem::getOrderSubId, sub.getId())
                        .orderByAsc(OrderItem::getId)),
                latestActiveAfterSale(sub.getId()));
    }

    /**
     * 批量查询子订单最新的进行中售后，避免列表 N+1。
     */
    private Map<Long, AfterSale> latestActiveAfterSales(Set<Long> subIds) {
        if (subIds.isEmpty()) {
            return Map.of();
        }
        List<AfterSale> afterSales = afterSaleMapper.selectList(new LambdaQueryWrapper<AfterSale>()
                .in(AfterSale::getSubOrderId, subIds)
                .in(AfterSale::getStatus, AfterSaleStatus.ACTIVE_STATUSES)
                .orderByDesc(AfterSale::getId));
        Map<Long, AfterSale> latest = new HashMap<>();
        for (AfterSale afterSale : afterSales) {
            latest.putIfAbsent(afterSale.getSubOrderId(), afterSale);
        }
        return latest;
    }

    private AfterSale latestActiveAfterSale(Long subId) {
        return afterSaleMapper.selectOne(new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getSubOrderId, subId)
                .in(AfterSale::getStatus, AfterSaleStatus.ACTIVE_STATUSES)
                .orderByDesc(AfterSale::getId)
                .last("LIMIT 1"));
    }

    private MerchantOrderVO toVO(OrderSub sub, OrderMain main, StoreInfo store, List<OrderItem> items,
                                 AfterSale activeAfterSale) {
        MerchantOrderVO vo = new MerchantOrderVO();
        vo.setId(sub.getId());
        vo.setSubOrderNo(sub.getSubOrderNo());
        vo.setMainOrderNo(main == null ? null : main.getOrderNo());
        vo.setStoreId(sub.getStoreId());
        vo.setStoreName(StringUtils.hasText(sub.getStoreName())
                ? sub.getStoreName() : (store == null ? null : store.getStoreName()));
        vo.setStatus(sub.getStatus());
        vo.setTotalAmount(sub.getTotalAmount());
        vo.setShippingFee(sub.getShippingFee());
        vo.setPayAmount(sub.getPayAmount());
        if (main != null) {
            vo.setReceiverName(main.getReceiverName());
            vo.setReceiverPhone(main.getReceiverPhone());
            vo.setReceiverAddress(joinAddress(main));
            vo.setRemark(main.getRemark());
            vo.setPayTime(main.getPayTime());
        }
        vo.setCreateTime(sub.getCreateTime());
        vo.setShipTime(sub.getShipTime());
        vo.setReceiveTime(sub.getReceiveTime());
        vo.setLogisticsCompany(sub.getLogisticsCompany());
        vo.setLogisticsNo(sub.getLogisticsNo());
        if (activeAfterSale != null) {
            vo.setAfterSaleId(activeAfterSale.getId());
            vo.setAfterSaleNo(activeAfterSale.getAfterSaleNo());
            vo.setAfterSaleType(activeAfterSale.getType());
            vo.setAfterSaleStatus(activeAfterSale.getStatus());
            vo.setAfterSaleReason(activeAfterSale.getReason());
            vo.setShippingBlocked(true);
        } else {
            vo.setShippingBlocked(false);
        }

        List<OrderItemVO> itemVOs = new ArrayList<>();
        for (OrderItem item : items) {
            OrderItemVO itemVO = new OrderItemVO();
            itemVO.setId(item.getId());
            itemVO.setProductId(item.getProductId());
            itemVO.setSkuId(item.getSkuId());
            itemVO.setProductName(item.getProductName());
            itemVO.setSkuSpec(item.getSkuSpec());
            itemVO.setProductImage(item.getProductImage());
            itemVO.setPrice(item.getPrice());
            itemVO.setQuantity(item.getQuantity());
            itemVO.setTotalAmount(item.getTotalAmount());
            itemVOs.add(itemVO);
        }
        vo.setItems(itemVOs);
        return vo;
    }

    private String joinAddress(OrderMain main) {
        StringBuilder sb = new StringBuilder();
        append(sb, main.getReceiverProvince());
        append(sb, main.getReceiverCity());
        append(sb, main.getReceiverDistrict());
        append(sb, main.getReceiverDetail());
        return sb.toString();
    }

    private void append(StringBuilder sb, String value) {
        if (StringUtils.hasText(value)) {
            sb.append(value);
        }
    }
}
