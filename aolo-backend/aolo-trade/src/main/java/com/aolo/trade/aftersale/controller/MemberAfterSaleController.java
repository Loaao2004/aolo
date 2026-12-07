package com.aolo.trade.aftersale.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.aftersale.dto.AfterSaleApplyDTO;
import com.aolo.trade.aftersale.dto.AfterSaleAuditDTO;
import com.aolo.trade.aftersale.dto.AfterSaleReturnDTO;
import com.aolo.trade.aftersale.service.AfterSaleService;
import com.aolo.trade.aftersale.vo.AfterSaleCreateVO;
import com.aolo.trade.aftersale.vo.AfterSaleDetailVO;
import com.aolo.trade.aftersale.vo.AfterSaleListVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 买家售后接口。
 */
@Tag(name = "买家售后")
@RestController
@RequestMapping("/api/member/after-sales")
public class MemberAfterSaleController {

    private final AfterSaleService afterSaleService;
    private final StpLogic memberStpLogic;

    public MemberAfterSaleController(AfterSaleService afterSaleService,
                                     @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.afterSaleService = afterSaleService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "申请售后")
    @PostMapping
    public R<AfterSaleCreateVO> apply(@Valid @RequestBody AfterSaleApplyDTO dto) {
        String afterSaleNo = afterSaleService.apply(memberStpLogic.getLoginIdAsLong(), dto);
        return R.ok(new AfterSaleCreateVO(afterSaleNo));
    }

    @Operation(summary = "买家售后列表")
    @GetMapping
    public R<PageResult<AfterSaleListVO>> page(@RequestParam(required = false) String status,
                                               PageQuery pageQuery) {
        return R.ok(afterSaleService.pageForMember(memberStpLogic.getLoginIdAsLong(), status, pageQuery));
    }

    @Operation(summary = "买家售后详情")
    @GetMapping("/{afterSaleNo}")
    public R<AfterSaleDetailVO> detail(@PathVariable String afterSaleNo) {
        return R.ok(afterSaleService.detailForMember(memberStpLogic.getLoginIdAsLong(), afterSaleNo));
    }

    @Operation(summary = "买家撤销售后")
    @PostMapping("/{afterSaleNo}/cancel")
    public R<Void> cancel(@PathVariable String afterSaleNo) {
        afterSaleService.cancel(memberStpLogic.getLoginIdAsLong(), afterSaleNo);
        return R.ok();
    }

    @Operation(summary = "买家填写退货物流")
    @PostMapping("/{afterSaleNo}/return")
    public R<Void> submitReturn(@PathVariable String afterSaleNo,
                                @Valid @RequestBody AfterSaleReturnDTO dto) {
        afterSaleService.submitReturn(memberStpLogic.getLoginIdAsLong(), afterSaleNo, dto);
        return R.ok();
    }

    @Operation(summary = "买家申请平台介入")
    @PostMapping("/{afterSaleNo}/arbitrate")
    public R<Void> requestArbitration(@PathVariable String afterSaleNo,
                                      @Valid @RequestBody(required = false) AfterSaleAuditDTO dto) {
        afterSaleService.requestArbitration(memberStpLogic.getLoginIdAsLong(), afterSaleNo,
                dto == null ? null : dto.getRemark());
        return R.ok();
    }
}
