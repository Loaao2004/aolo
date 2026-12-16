package com.aolo.trade.aftersale.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.trade.aftersale.dto.AfterSaleSlaConfigUpdateDTO;
import com.aolo.trade.aftersale.entity.AfterSaleSlaConfig;
import com.aolo.trade.aftersale.mapper.AfterSaleSlaConfigMapper;
import com.aolo.trade.aftersale.vo.AfterSaleSlaConfigVO;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 售后 SLA 阈值配置：单行表 + 内存缓存；修改后立即生效，列表计算与超时催办共用。
 */
@Slf4j
@Service
public class AfterSaleSlaConfigService {

    public static final int DEFAULT_WARN_HOURS = 24;
    public static final int DEFAULT_OVERDUE_HOURS = 48;
    private static final long CONFIG_ID = 1L;

    private final AfterSaleSlaConfigMapper configMapper;

    private volatile int warnHours = DEFAULT_WARN_HOURS;
    private volatile int overdueHours = DEFAULT_OVERDUE_HOURS;

    public AfterSaleSlaConfigService(AfterSaleSlaConfigMapper configMapper) {
        this.configMapper = configMapper;
    }

    @PostConstruct
    public void load() {
        try {
            AfterSaleSlaConfig config = configMapper.selectById(CONFIG_ID);
            if (config != null) {
                applyToCache(config);
            }
        } catch (Exception e) {
            log.warn("加载售后 SLA 阈值配置失败，使用默认值 {}/{}h: {}",
                    DEFAULT_WARN_HOURS, DEFAULT_OVERDUE_HOURS, e.getMessage());
        }
    }

    /** 当前预警阈值（小时）。 */
    public int warnHours() {
        return warnHours;
    }

    /** 当前超时阈值（小时）。 */
    public int overdueHours() {
        return overdueHours;
    }

    public AfterSaleSlaConfigVO getConfig() {
        try {
            AfterSaleSlaConfig config = configMapper.selectById(CONFIG_ID);
            if (config != null) {
                return AfterSaleSlaConfigVO.of(config.getWarnHours(), config.getOverdueHours(),
                        config.getUpdateBy(), config.getUpdateTime());
            }
        } catch (Exception e) {
            log.warn("查询售后 SLA 阈值配置失败，返回当前生效值: {}", e.getMessage());
        }
        return AfterSaleSlaConfigVO.of(warnHours, overdueHours, null, null);
    }

    @Transactional
    public AfterSaleSlaConfigVO update(Long operatorId, AfterSaleSlaConfigUpdateDTO dto) {
        int warn = dto.getWarnHours();
        int overdue = dto.getOverdueHours();
        if (overdue <= warn) {
            throw new BizException(ErrorCode.BAD_REQUEST, "超时阈值必须大于预警阈值");
        }
        LocalDateTime now = LocalDateTime.now();
        AfterSaleSlaConfig config = new AfterSaleSlaConfig();
        config.setId(CONFIG_ID);
        config.setWarnHours(warn);
        config.setOverdueHours(overdue);
        config.setUpdateBy(operatorId);
        config.setUpdateTime(now);
        if (configMapper.selectById(CONFIG_ID) == null) {
            configMapper.insert(config);
        } else {
            configMapper.updateById(config);
        }
        warnHours = warn;
        overdueHours = overdue;
        AfterSaleSlaConfig saved = configMapper.selectById(CONFIG_ID);
        if (saved == null) {
            return AfterSaleSlaConfigVO.of(warn, overdue, operatorId, now);
        }
        return AfterSaleSlaConfigVO.of(saved.getWarnHours(), saved.getOverdueHours(),
                saved.getUpdateBy(), saved.getUpdateTime());
    }

    private void applyToCache(AfterSaleSlaConfig config) {
        if (config.getWarnHours() != null && config.getWarnHours() > 0) {
            warnHours = config.getWarnHours();
        }
        if (config.getOverdueHours() != null && config.getOverdueHours() > 0) {
            overdueHours = config.getOverdueHours();
        }
    }
}
