package com.aolo.account.internal.controller;

import com.aolo.account.internal.dto.AuditHistoryRecordRequest;
import com.aolo.account.internal.dto.InternalMemberVO;
import com.aolo.account.internal.dto.InternalMerchantUserVO;
import com.aolo.account.internal.dto.InternalMerchantVO;
import com.aolo.account.internal.dto.PlatformAuditLogRequest;
import com.aolo.account.internal.service.AccountInternalService;
import com.aolo.account.member.vo.AddressVO;
import com.aolo.account.merchant.vo.StoreVO;
import com.aolo.common.response.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Phase 3.3：账户域内部 API（仅服务间调用；不经网关暴露，网关只转发 /api/**、/uploads/**、/demo/**）。
 * 返回统一 R 结构，调用方按 R.code 映射回原业务异常（401/403/400/404 口径与拆分前一致）。
 */
@RestController
@RequestMapping("/internal/account")
public class AccountInternalController {

    private final AccountInternalService accountInternalService;

    public AccountInternalController(AccountInternalService accountInternalService) {
        this.accountInternalService = accountInternalService;
    }

    @GetMapping("/merchant-users/{id}")
    public R<InternalMerchantUserVO> requireActiveMerchantUser(@PathVariable Long id) {
        return R.ok(accountInternalService.requireActiveMerchantUser(id));
    }

    @GetMapping("/merchant-users/{id}/permissions")
    public R<List<String>> merchantPermissions(@PathVariable Long id) {
        return R.ok(accountInternalService.merchantPermissions(id));
    }

    @GetMapping("/merchant-users/{id}/roles")
    public R<List<String>> merchantRoles(@PathVariable Long id) {
        return R.ok(accountInternalService.merchantRoles(id));
    }

    @GetMapping("/merchants/{id}/approved")
    public R<Boolean> isApprovedMerchant(@PathVariable Long id) {
        return R.ok(accountInternalService.isApprovedMerchant(id));
    }

    @GetMapping("/merchants/{id}")
    public R<InternalMerchantVO> findMerchant(@PathVariable Long id) {
        return R.ok(accountInternalService.findMerchant(id));
    }

    @PostMapping("/merchants/names")
    public R<List<InternalMerchantVO>> merchantNames(@RequestBody List<Long> merchantIds) {
        return R.ok(accountInternalService.merchantNames(merchantIds));
    }

    @PostMapping("/members/batch")
    public R<List<InternalMemberVO>> findMembers(@RequestBody List<Long> memberIds) {
        return R.ok(accountInternalService.findMembers(memberIds));
    }

    @GetMapping("/members/{memberId}/addresses")
    public R<List<AddressVO>> listAddresses(@PathVariable Long memberId) {
        return R.ok(accountInternalService.listAddresses(memberId));
    }

    @GetMapping("/members/{memberId}/addresses/resolve")
    public R<AddressVO> resolveAddress(@PathVariable Long memberId,
                                       @RequestParam(required = false) Long addressId) {
        return R.ok(accountInternalService.resolveAddress(memberId, addressId));
    }

    @GetMapping("/stores/{id}")
    public R<StoreVO> findStore(@PathVariable Long id) {
        return R.ok(accountInternalService.findStore(id));
    }

    @PostMapping("/stores/batch")
    public R<List<StoreVO>> findStores(@RequestBody List<Long> storeIds) {
        return R.ok(accountInternalService.findStores(storeIds));
    }

    @GetMapping("/stores/by-merchant/{merchantId}")
    public R<StoreVO> findStoreByMerchantId(@PathVariable Long merchantId) {
        return R.ok(accountInternalService.findStoreByMerchantId(merchantId));
    }

    @GetMapping("/stores/open-approved")
    public R<List<StoreVO>> listOpenApprovedStores() {
        return R.ok(accountInternalService.listOpenApprovedStores());
    }

    @GetMapping("/stores/search")
    public R<List<StoreVO>> searchOpenApprovedStores(@RequestParam(required = false) String keyword,
                                                     @RequestParam(defaultValue = "10") int limit) {
        return R.ok(accountInternalService.searchOpenApprovedStores(keyword, limit));
    }

    @GetMapping("/platform/users/{id}/permissions")
    public R<List<String>> platformPermissions(@PathVariable Long id) {
        return R.ok(accountInternalService.platformPermissions(id));
    }

    @GetMapping("/platform/users/{id}/roles")
    public R<List<String>> platformRoles(@PathVariable Long id) {
        return R.ok(accountInternalService.platformRoles(id));
    }

    @GetMapping("/platform/users/active-ids")
    public R<List<Long>> activePlatformUserIds() {
        return R.ok(accountInternalService.activePlatformUserIds());
    }

    @PostMapping("/audit-history")
    public R<Void> recordAuditHistory(@RequestBody AuditHistoryRecordRequest request) {
        accountInternalService.recordAuditHistory(request);
        return R.ok();
    }

    @PostMapping("/platform/audit-logs")
    public R<Void> savePlatformAuditLog(@RequestBody PlatformAuditLogRequest request) {
        accountInternalService.savePlatformAuditLog(request);
        return R.ok();
    }
}
