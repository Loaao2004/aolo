package com.aolo.trade.seckill.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.seckill.dto.SeckillActivityDTO;
import com.aolo.trade.seckill.dto.SeckillItemDTO;
import com.aolo.trade.seckill.service.SeckillService;
import com.aolo.trade.seckill.vo.SeckillActivityDetailVO;
import com.aolo.trade.seckill.vo.SeckillActivityVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台秒杀管理接口。
 */
@Tag(name = "平台秒杀")
@RestController
@RequestMapping("/api/platform/seckill")
public class PlatformSeckillController {

    private final SeckillService seckillService;
    private final StpLogic platformStpLogic;

    public PlatformSeckillController(SeckillService seckillService,
                                     @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.seckillService = seckillService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "创建秒杀活动")
    @PostMapping("/activities")
    public R<Long> createActivity(@Valid @RequestBody SeckillActivityDTO dto) {
        return R.ok(seckillService.createActivity(platformStpLogic.getLoginIdAsLong(), dto));
    }

    @Operation(summary = "平台秒杀活动列表")
    @GetMapping("/activities")
    public R<PageResult<SeckillActivityVO>> pageActivities(@RequestParam(required = false) String status,
                                                           @RequestParam(required = false) String keyword,
                                                           PageQuery pageQuery) {
        return R.ok(seckillService.pagePlatform(status, keyword, pageQuery));
    }

    @Operation(summary = "平台秒杀活动详情")
    @GetMapping("/activities/{id}")
    public R<SeckillActivityDetailVO> activityDetail(@PathVariable Long id) {
        return R.ok(seckillService.platformDetail(id));
    }

    @Operation(summary = "修改秒杀活动")
    @PutMapping("/activities/{id}")
    public R<Void> updateActivity(@PathVariable Long id, @Valid @RequestBody SeckillActivityDTO dto) {
        seckillService.updateActivity(id, dto);
        return R.ok();
    }

    @Operation(summary = "启用秒杀活动")
    @PostMapping("/activities/{id}/enable")
    public R<Void> enableActivity(@PathVariable Long id) {
        seckillService.enableActivity(id);
        return R.ok();
    }

    @Operation(summary = "停用秒杀活动")
    @PostMapping("/activities/{id}/disable")
    public R<Void> disableActivity(@PathVariable Long id) {
        seckillService.disableActivity(id);
        return R.ok();
    }

    @Operation(summary = "删除秒杀活动")
    @DeleteMapping("/activities/{id}")
    public R<Void> deleteActivity(@PathVariable Long id) {
        seckillService.deleteActivity(id);
        return R.ok();
    }

    @Operation(summary = "添加秒杀商品")
    @PostMapping("/activities/{id}/items")
    public R<Long> addItem(@PathVariable Long id, @Valid @RequestBody SeckillItemDTO dto) {
        return R.ok(seckillService.addItem(id, dto));
    }

    @Operation(summary = "修改秒杀商品")
    @PutMapping("/items/{itemId}")
    public R<Void> updateItem(@PathVariable Long itemId, @Valid @RequestBody SeckillItemDTO dto) {
        seckillService.updateItem(itemId, dto);
        return R.ok();
    }

    @Operation(summary = "删除秒杀商品")
    @DeleteMapping("/items/{itemId}")
    public R<Void> deleteItem(@PathVariable Long itemId) {
        seckillService.deleteItem(itemId);
        return R.ok();
    }
}
