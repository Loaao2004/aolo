package com.aolo.trade.seckill.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.order.vo.OrderCreateVO;
import com.aolo.trade.seckill.dto.SeckillOrderDTO;
import com.aolo.trade.seckill.service.SeckillOrderService;
import com.aolo.trade.seckill.vo.SeckillRecordVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 买家秒杀接口。
 */
@Tag(name = "买家秒杀")
@RestController
@RequestMapping("/api/member/seckill")
public class MemberSeckillController {

    private final SeckillOrderService seckillOrderService;
    private final StpLogic memberStpLogic;

    public MemberSeckillController(SeckillOrderService seckillOrderService,
                                   @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.seckillOrderService = seckillOrderService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "秒杀下单")
    @PostMapping("/items/{itemId}/orders")
    @com.aolo.common.ratelimit.RateLimit(name = "seckill-order", limit = 30, windowSeconds = 60)
    public R<OrderCreateVO> createOrder(@PathVariable Long itemId,
                                        @Valid @RequestBody SeckillOrderDTO dto) {
        return R.ok(seckillOrderService.create(memberStpLogic.getLoginIdAsLong(), itemId, dto));
    }

    @Operation(summary = "我的秒杀记录")
    @GetMapping("/records")
    public R<PageResult<SeckillRecordVO>> records(PageQuery pageQuery) {
        return R.ok(seckillOrderService.pageRecords(memberStpLogic.getLoginIdAsLong(), pageQuery));
    }
}
