package com.aolo.trade.seckill.controller;

import com.aolo.common.response.R;
import com.aolo.trade.seckill.service.SeckillService;
import com.aolo.trade.seckill.vo.SeckillActivityDetailVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 公开秒杀接口。
 */
@Tag(name = "公开秒杀")
@RestController
@RequestMapping("/api/public/seckill")
public class PublicSeckillController {

    private final SeckillService seckillService;

    public PublicSeckillController(SeckillService seckillService) {
        this.seckillService = seckillService;
    }

    @Operation(summary = "进行中/即将开始的秒杀活动")
    @GetMapping("/activities")
    public R<List<SeckillActivityDetailVO>> activities() {
        return R.ok(seckillService.publicActivities());
    }

    @Operation(summary = "秒杀活动详情")
    @GetMapping("/activities/{id}")
    public R<SeckillActivityDetailVO> activityDetail(@PathVariable Long id) {
        return R.ok(seckillService.publicActivity(id));
    }
}
