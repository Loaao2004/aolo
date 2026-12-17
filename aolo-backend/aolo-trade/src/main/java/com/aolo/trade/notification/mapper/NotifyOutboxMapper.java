package com.aolo.trade.notification.mapper;

import com.aolo.trade.notification.entity.NotifyOutbox;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface NotifyOutboxMapper extends BaseMapper<NotifyOutbox> {

    @Select("SELECT COUNT(*) FROM notify_outbox WHERE status = 'NEW'")
    long countPending();
}
