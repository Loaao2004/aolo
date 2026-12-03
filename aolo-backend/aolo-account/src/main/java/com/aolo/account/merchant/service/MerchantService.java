package com.aolo.account.merchant.service;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.account.merchant.vo.MerchantAccountVO;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 平台商家账号管理服务。
 */
@Service
public class MerchantService {

    private final MerchantMapper merchantMapper;
    private final StoreMapper storeMapper;

    public MerchantService(MerchantMapper merchantMapper, StoreMapper storeMapper) {
        this.merchantMapper = merchantMapper;
        this.storeMapper = storeMapper;
    }

    public PageResult<MerchantAccountVO> page(String status, String keyword, PageQuery pageQuery) {
        Page<Merchant> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<Merchant> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(Merchant::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(Merchant::getMerchantName, keyword)
                    .or().like(Merchant::getMerchantNo, keyword)
                    .or().like(Merchant::getContactName, keyword)
                    .or().like(Merchant::getContactPhone, keyword));
        }
        wrapper.orderByDesc(Merchant::getCreateTime);

        Page<Merchant> result = merchantMapper.selectPage(page, wrapper);
        List<MerchantAccountVO> list = result.getRecords().stream()
                .map(merchant -> MerchantAccountVO.from(merchant, getStore(merchant.getId())))
                .toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    @Transactional
    public void updateStatus(Long id, String status) {
        Merchant merchant = merchantMapper.selectById(id);
        if (merchant == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "商家不存在");
        }
        if (!"APPROVED".equals(merchant.getStatus()) && !"DISABLED".equals(merchant.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前商家状态不允许启用或禁用");
        }
        if (status.equals(merchant.getStatus())) {
            return;
        }
        int updated = merchantMapper.update(null, new LambdaUpdateWrapper<Merchant>()
                .eq(Merchant::getId, id)
                .eq(Merchant::getStatus, merchant.getStatus())
                .set(Merchant::getStatus, status));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "商家状态已变化，请重试");
        }
    }

    private Store getStore(Long merchantId) {
        return storeMapper.selectOne(new LambdaQueryWrapper<Store>()
                .eq(Store::getMerchantId, merchantId)
                .last("LIMIT 1"));
    }
}
