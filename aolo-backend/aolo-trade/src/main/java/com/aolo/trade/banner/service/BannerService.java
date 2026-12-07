package com.aolo.trade.banner.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.banner.dto.BannerCreateDTO;
import com.aolo.trade.banner.entity.Banner;
import com.aolo.trade.banner.mapper.BannerMapper;
import com.aolo.trade.banner.vo.BannerVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 首页 Banner 服务。
 */
@Service
public class BannerService {

    private static final String STATUS_ENABLED = "ENABLED";
    private static final String STATUS_DISABLED = "DISABLED";
    private static final String DEFAULT_POSITION = "HOME_TOP";
    private static final Set<String> POSITIONS = Set.of("HOME_TOP", "HOME_MIDDLE", "HOME_BOTTOM");

    private final BannerMapper bannerMapper;

    public BannerService(BannerMapper bannerMapper) {
        this.bannerMapper = bannerMapper;
    }

    public PageResult<BannerVO> pagePlatform(String status, PageQuery pageQuery) {
        Page<Banner> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<Banner> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(Banner::getStatus, status);
        }
        wrapper.orderByAsc(Banner::getSortOrder).orderByDesc(Banner::getId);
        Page<Banner> result = bannerMapper.selectPage(page, wrapper);
        List<BannerVO> list = result.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    public BannerVO detail(Long id) {
        return toVO(getById(id));
    }

    @Transactional
    public Long create(Long platformUserId, BannerCreateDTO dto) {
        validate(dto);
        Banner banner = new Banner();
        banner.setTitle(dto.getTitle().trim());
        banner.setImageUrl(dto.getImageUrl().trim());
        banner.setLinkUrl(dto.getLinkUrl());
        banner.setPosition(normalizePosition(dto.getPosition()));
        banner.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        banner.setStatus(Boolean.FALSE.equals(dto.getEnabled()) ? STATUS_DISABLED : STATUS_ENABLED);
        banner.setStartTime(dto.getStartTime());
        banner.setEndTime(dto.getEndTime());
        banner.setCreateBy(platformUserId);
        bannerMapper.insert(banner);
        return banner.getId();
    }

    @Transactional
    public void update(Long id, BannerCreateDTO dto) {
        validate(dto);
        Banner banner = getById(id);
        banner.setTitle(dto.getTitle().trim());
        banner.setImageUrl(dto.getImageUrl().trim());
        banner.setLinkUrl(dto.getLinkUrl());
        banner.setPosition(normalizePosition(dto.getPosition()));
        banner.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        banner.setStartTime(dto.getStartTime());
        banner.setEndTime(dto.getEndTime());
        if (dto.getEnabled() != null) {
            banner.setStatus(dto.getEnabled() ? STATUS_ENABLED : STATUS_DISABLED);
        }
        bannerMapper.updateById(banner);
    }

    @Transactional
    public void enable(Long id) {
        Banner banner = getById(id);
        banner.setStatus(STATUS_ENABLED);
        bannerMapper.updateById(banner);
    }

    @Transactional
    public void disable(Long id) {
        Banner banner = getById(id);
        banner.setStatus(STATUS_DISABLED);
        bannerMapper.updateById(banner);
    }

    @Transactional
    public void delete(Long id) {
        getById(id);
        bannerMapper.deleteById(id);
    }

    public List<BannerVO> publicList(String position) {
        String target = normalizePosition(position);
        LocalDateTime now = LocalDateTime.now();
        List<Banner> list = bannerMapper.selectList(new LambdaQueryWrapper<Banner>()
                .eq(Banner::getPosition, target)
                .eq(Banner::getStatus, STATUS_ENABLED)
                .and(w -> w.isNull(Banner::getStartTime).or().le(Banner::getStartTime, now))
                .and(w -> w.isNull(Banner::getEndTime).or().ge(Banner::getEndTime, now))
                .orderByAsc(Banner::getSortOrder)
                .orderByDesc(Banner::getId));
        return list.stream().map(this::toVO).toList();
    }

    private Banner getById(Long id) {
        Banner banner = bannerMapper.selectById(id);
        if (banner == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "Banner 不存在");
        }
        return banner;
    }

    private void validate(BannerCreateDTO dto) {
        if (!StringUtils.hasText(dto.getImageUrl())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "图片地址不能为空");
        }
        if (!StringUtils.hasText(dto.getPosition())) {
            dto.setPosition(DEFAULT_POSITION);
        }
        if (!POSITIONS.contains(dto.getPosition())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的 Banner 位置");
        }
        if (dto.getStartTime() != null && dto.getEndTime() != null
                && !dto.getEndTime().isAfter(dto.getStartTime())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "结束时间必须晚于开始时间");
        }
    }

    private String normalizePosition(String position) {
        if (!StringUtils.hasText(position)) {
            return DEFAULT_POSITION;
        }
        if (!POSITIONS.contains(position)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的 Banner 位置");
        }
        return position;
    }

    private BannerVO toVO(Banner banner) {
        BannerVO vo = new BannerVO();
        vo.setId(banner.getId());
        vo.setTitle(banner.getTitle());
        vo.setImageUrl(banner.getImageUrl());
        vo.setLinkUrl(banner.getLinkUrl());
        vo.setPosition(banner.getPosition());
        vo.setSortOrder(banner.getSortOrder());
        vo.setStatus(banner.getStatus());
        vo.setStartTime(banner.getStartTime());
        vo.setEndTime(banner.getEndTime());
        vo.setCreateTime(banner.getCreateTime());
        vo.setUpdateTime(banner.getUpdateTime());
        return vo;
    }
}
