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
 * 售后 SLA 阈值配置：单行表为权威数据源。
 * 多实例：不再依赖实例本地缓存作为权威值——每次按需从 DB 读取（列表/详情每请求只读一次，见 AfterSaleService#thresholds），
 * 保证 PATCH/PUT 配置后其余实例立即生效；DB 读取异常时才回退最近一次成功读取值/默认值。
 */
@Slf4j
@Service
public class AfterSaleSlaConfigService {

    public static final int DEFAULT_WARN_HOURS = 24;
    public static final int DEFAULT_OVERDUE_HOURS = 48;
    private static final long CONFIG_ID = 1L;

    private final AfterSaleSlaConfigMapper configMapper;

    /** 仅作 DB 读取失败时的兜底，不作为权威缓存。 */
    private volatile Thresholds fallback = new Thresholds(DEFAULT_WARN_HOURS, DEFAULT_OVERDUE_HOURS);

    public AfterSaleSlaConfigService(AfterSaleSlaConfigMapper configMapper) {
        this.configMapper = configMapper;
    }

    /** 当前生效阈值（小时）。 */
    public record Thresholds(int warnHours, int overdueHours) {
    }

    @PostConstruct
    public void load() {
        Thresholds current = thresholds();
        log.debug("加载售后 SLA 阈值配置: {}/{}h", current.warnHours(), current.overdueHours());
    }

    /**
     * 从 DB 读取当前生效阈值（每次调用查询一次 DB）；DB 异常或未配置时回退最近一次成功值/默认值。
     * 列表/详情等批量场景应在请求入口调用一次并复用结果，避免逐行查询。
     */
    public Thresholds thresholds() {
        try {
            AfterSaleSlaConfig config = configMapper.selectById(CONFIG_ID);
            if (config != null) {
                Thresholds loaded = new Thresholds(
                        positiveOrDefault(config.getWarnHours(), fallback.warnHours()),
                        positiveOrDefault(config.getOverdueHours(), fallback.overdueHours()));
                fallback = loaded;
                return loaded;
            }
        } catch (Exception e) {
            log.warn("读取售后 SLA 阈值配置失败，使用最近一次生效值 {}/{}h: {}",
                    fallback.warnHours(), fallback.overdueHours(), e.getMessage());
        }
        return fallback;
    }

    /** 当前预警阈值（小时）。 */
    public int warnHours() {
        return thresholds().warnHours();
    }

    /** 当前超时阈值（小时）。 */
    public int overdueHours() {
        return thresholds().overdueHours();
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
        return AfterSaleSlaConfigVO.of(fallback.warnHours(), fallback.overdueHours(), null, null);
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
        fallback = new Thresholds(warn, overdue);
        AfterSaleSlaConfig saved = configMapper.selectById(CONFIG_ID);
        if (saved == null) {
            return AfterSaleSlaConfigVO.of(warn, overdue, operatorId, now);
        }
        return AfterSaleSlaConfigVO.of(saved.getWarnHours(), saved.getOverdueHours(),
                saved.getUpdateBy(), saved.getUpdateTime());
    }

    private static int positiveOrDefault(Integer value, int defaultValue) {
        return value != null && value > 0 ? value : defaultValue;
    }
}
