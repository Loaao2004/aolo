package com.aolo.trade.aftersale.service;

import com.aolo.trade.aftersale.entity.AfterSaleLog;
import com.aolo.trade.aftersale.mapper.AfterSaleLogMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 售后操作日志。
 */
@Service
public class AfterSaleLogService {

    private final AfterSaleLogMapper afterSaleLogMapper;

    public AfterSaleLogService(AfterSaleLogMapper afterSaleLogMapper) {
        this.afterSaleLogMapper = afterSaleLogMapper;
    }

    public void log(Long afterSaleId, String operatorType, Long operatorId,
                    String action, String fromStatus, String toStatus, String remark) {
        AfterSaleLog log = new AfterSaleLog();
        log.setAfterSaleId(afterSaleId);
        log.setOperatorType(operatorType);
        log.setOperatorId(operatorId);
        log.setAction(action);
        log.setFromStatus(fromStatus);
        log.setToStatus(toStatus);
        log.setRemark(remark);
        log.setCreateTime(LocalDateTime.now());
        afterSaleLogMapper.insert(log);
    }

    public List<AfterSaleLog> list(Long afterSaleId) {
        return afterSaleLogMapper.selectList(new LambdaQueryWrapper<AfterSaleLog>()
                .eq(AfterSaleLog::getAfterSaleId, afterSaleId)
                .orderByAsc(AfterSaleLog::getId));
    }
}
