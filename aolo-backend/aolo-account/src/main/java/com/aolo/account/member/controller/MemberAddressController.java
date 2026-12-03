package com.aolo.account.member.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.member.dto.AddressSaveDTO;
import com.aolo.account.member.service.MemberAddressService;
import com.aolo.account.member.vo.AddressVO;
import com.aolo.common.response.R;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 买家收货地址接口。
 */
@Tag(name = "买家收货地址")
@RestController
@RequestMapping("/api/member/addresses")
public class MemberAddressController {

    private final MemberAddressService memberAddressService;
    private final StpLogic memberStpLogic;

    public MemberAddressController(MemberAddressService memberAddressService,
                                   @Qualifier("memberStpLogic") StpLogic memberStpLogic) {
        this.memberAddressService = memberAddressService;
        this.memberStpLogic = memberStpLogic;
    }

    @Operation(summary = "收货地址列表")
    @GetMapping
    public R<List<AddressVO>> list() {
        return R.ok(memberAddressService.list(memberStpLogic.getLoginIdAsLong()));
    }

    @Operation(summary = "新增收货地址")
    @PostMapping
    public R<Long> create(@Valid @RequestBody AddressSaveDTO dto) {
        return R.ok(memberAddressService.create(memberStpLogic.getLoginIdAsLong(), dto));
    }

    @Operation(summary = "修改收货地址")
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody AddressSaveDTO dto) {
        memberAddressService.update(memberStpLogic.getLoginIdAsLong(), id, dto);
        return R.ok();
    }

    @Operation(summary = "删除收货地址")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        memberAddressService.delete(memberStpLogic.getLoginIdAsLong(), id);
        return R.ok();
    }

    @Operation(summary = "设为默认地址")
    @PutMapping("/{id}/default")
    public R<Void> setDefault(@PathVariable Long id) {
        memberAddressService.setDefault(memberStpLogic.getLoginIdAsLong(), id);
        return R.ok();
    }
}
