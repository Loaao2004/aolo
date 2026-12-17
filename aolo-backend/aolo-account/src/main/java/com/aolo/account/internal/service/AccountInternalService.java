package com.aolo.account.internal.service;

import com.aolo.account.internal.dto.AuditHistoryRecordRequest;
import com.aolo.account.internal.dto.InternalMemberVO;
import com.aolo.account.internal.dto.InternalMerchantUserVO;
import com.aolo.account.internal.dto.InternalMerchantVO;
import com.aolo.account.internal.dto.PlatformAuditLogRequest;
import com.aolo.account.member.entity.Member;
import com.aolo.account.member.entity.MemberAddress;
import com.aolo.account.member.mapper.MemberAddressMapper;
import com.aolo.account.member.mapper.MemberMapper;
import com.aolo.account.member.service.MemberAddressService;
import com.aolo.account.member.vo.AddressVO;
import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.account.merchant.service.MerchantPermissionService;
import com.aolo.account.merchant.vo.StoreVO;
import com.aolo.account.platform.audit.service.AuditHistoryService;
import com.aolo.account.platform.entity.PlatformAuditLog;
import com.aolo.account.platform.entity.PlatformUser;
import com.aolo.account.platform.mapper.PlatformUserMapper;
import com.aolo.account.platform.service.PlatformAuditService;
import com.aolo.account.platform.service.PlatformRbacService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Phase 3.3：账户域内部 API 服务（供 trade / product / admin-bff / notify 经 HTTP 调用）。
 * 口径与拆分前 aolo-integration 本地适配器 / notify 只读 SQL 完全一致，保证错误码、文案与查询顺序不变。
 */
@Service
public class AccountInternalService {

    private final MerchantAccessService merchantAccessService;
    private final MerchantMapper merchantMapper;
    private final StoreMapper storeMapper;
    private final MemberMapper memberMapper;
    private final MemberAddressMapper memberAddressMapper;
    private final MemberAddressService memberAddressService;
    private final PlatformRbacService platformRbacService;
    private final MerchantPermissionService merchantPermissionService;
    private final AuditHistoryService auditHistoryService;
    private final PlatformAuditService platformAuditService;
    private final PlatformUserMapper platformUserMapper;

    public AccountInternalService(MerchantAccessService merchantAccessService,
                                  MerchantMapper merchantMapper,
                                  StoreMapper storeMapper,
                                  MemberMapper memberMapper,
                                  MemberAddressMapper memberAddressMapper,
                                  MemberAddressService memberAddressService,
                                  PlatformRbacService platformRbacService,
                                  MerchantPermissionService merchantPermissionService,
                                  AuditHistoryService auditHistoryService,
                                  PlatformAuditService platformAuditService,
                                  PlatformUserMapper platformUserMapper) {
        this.merchantAccessService = merchantAccessService;
        this.merchantMapper = merchantMapper;
        this.storeMapper = storeMapper;
        this.memberMapper = memberMapper;
        this.memberAddressMapper = memberAddressMapper;
        this.memberAddressService = memberAddressService;
        this.platformRbacService = platformRbacService;
        this.merchantPermissionService = merchantPermissionService;
        this.auditHistoryService = auditHistoryService;
        this.platformAuditService = platformAuditService;
        this.platformUserMapper = platformUserMapper;
    }

    // ------------------------------------------------------------
    // 商家 / 店铺
    // ------------------------------------------------------------

    public InternalMerchantUserVO requireActiveMerchantUser(Long merchantUserId) {
        MerchantUser user = merchantAccessService.requireActiveUser(merchantUserId);
        return toMerchantUserVO(user);
    }

    public boolean isApprovedMerchant(Long merchantId) {
        return merchantAccessService.isApprovedMerchant(merchantId);
    }

    public InternalMerchantVO findMerchant(Long merchantId) {
        return toMerchantVO(merchantMapper.selectById(merchantId));
    }

    public List<InternalMerchantVO> merchantNames(List<Long> merchantIds) {
        if (merchantIds == null || merchantIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = merchantIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        return merchantMapper.selectBatchIds(ids).stream().map(AccountInternalService::toMerchantVO).toList();
    }

    public StoreVO findStore(Long storeId) {
        return StoreVO.from(storeMapper.selectById(storeId));
    }

    public List<StoreVO> findStores(List<Long> storeIds) {
        if (storeIds == null || storeIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = storeIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        return storeMapper.selectBatchIds(ids).stream().map(StoreVO::from).toList();
    }

    public StoreVO findStoreByMerchantId(Long merchantId) {
        Store store = storeMapper.selectOne(new LambdaQueryWrapper<Store>()
                .eq(Store::getMerchantId, merchantId)
                .last("LIMIT 1"));
        return StoreVO.from(store);
    }

    public List<StoreVO> listOpenApprovedStores() {
        List<Store> stores = storeMapper.selectList(new LambdaQueryWrapper<Store>()
                .eq(Store::getStatus, "OPEN"));
        if (stores.isEmpty()) {
            return List.of();
        }
        List<Long> merchantIds = stores.stream().map(Store::getMerchantId).distinct().toList();
        Set<Long> approvedIds = merchantMapper.selectList(new LambdaQueryWrapper<Merchant>()
                        .in(Merchant::getId, merchantIds)
                        .eq(Merchant::getStatus, "APPROVED"))
                .stream()
                .map(Merchant::getId)
                .collect(Collectors.toSet());
        return stores.stream()
                .filter(store -> approvedIds.contains(store.getMerchantId()))
                .map(StoreVO::from)
                .toList();
    }

    public List<StoreVO> searchOpenApprovedStores(String keyword, int limit) {
        List<Long> approvedMerchantIds = merchantMapper.selectList(new LambdaQueryWrapper<Merchant>()
                        .select(Merchant::getId)
                        .eq(Merchant::getStatus, "APPROVED"))
                .stream()
                .map(Merchant::getId)
                .toList();
        if (approvedMerchantIds.isEmpty()) {
            return List.of();
        }
        int safeLimit = Math.max(1, Math.min(limit, 100));
        LambdaQueryWrapper<Store> wrapper = new LambdaQueryWrapper<Store>()
                .eq(Store::getStatus, "OPEN")
                .in(Store::getMerchantId, approvedMerchantIds);
        if (StringUtils.hasText(keyword)) {
            wrapper.like(Store::getStoreName, keyword);
        }
        wrapper.orderByDesc(Store::getCreateTime).last("LIMIT " + safeLimit);
        return storeMapper.selectList(wrapper).stream().map(StoreVO::from).toList();
    }

    // ------------------------------------------------------------
    // 买家 / 收货地址
    // ------------------------------------------------------------

    public List<InternalMemberVO> findMembers(List<Long> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = memberIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        return memberMapper.selectBatchIds(ids).stream().map(AccountInternalService::toMemberVO).toList();
    }

    public List<AddressVO> listAddresses(Long memberId) {
        return memberAddressService.list(memberId);
    }

    public AddressVO resolveAddress(Long memberId, Long addressId) {
        MemberAddress address;
        if (addressId != null) {
            address = memberAddressMapper.selectById(addressId);
            if (address == null || !memberId.equals(address.getMemberId())) {
                throw new BizException(ErrorCode.NOT_FOUND, "收货地址不存在");
            }
        } else {
            address = memberAddressMapper.selectOne(new LambdaQueryWrapper<MemberAddress>()
                    .eq(MemberAddress::getMemberId, memberId)
                    .eq(MemberAddress::getIsDefault, true)
                    .last("LIMIT 1"));
            if (address == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "请先选择收货地址");
            }
        }
        return AddressVO.from(address);
    }

    // ------------------------------------------------------------
    // 权限 / 角色 / 审计
    // ------------------------------------------------------------

    public List<String> platformPermissions(Long userId) {
        return platformRbacService.permissionsOf(userId);
    }

    public List<String> platformRoles(Long userId) {
        return platformRbacService.roleKeysOf(userId);
    }

    public List<String> merchantPermissions(Long merchantUserId) {
        return merchantPermissionService.permissionsOf(merchantUserId);
    }

    public List<String> merchantRoles(Long merchantUserId) {
        return merchantPermissionService.rolesOf(merchantUserId);
    }

    @Transactional
    /**
     * Phase 3.6：启用中的平台账号 ID 列表（供交易域发送平台通知，替代其直读 platform_user 表）。
     */
    public List<Long> activePlatformUserIds() {
        return platformUserMapper.selectList(new LambdaQueryWrapper<PlatformUser>()
                        .eq(PlatformUser::getStatus, "NORMAL")
                        .orderByAsc(PlatformUser::getId))
                .stream()
                .map(PlatformUser::getId)
                .collect(Collectors.toList());
    }

    public void recordAuditHistory(AuditHistoryRecordRequest request) {
        auditHistoryService.record(request.getBizType(), request.getBizId(), request.getMerchantId(),
                request.getBizNo(), request.getBizName(), request.getAction(), request.getRemark(),
                request.getOperatorId());
    }

    @Transactional
    public void savePlatformAuditLog(PlatformAuditLogRequest request) {
        PlatformAuditLog log = new PlatformAuditLog();
        log.setUserId(request.getUserId());
        if (request.getUserId() != null) {
            PlatformUser user = platformUserMapper.selectById(request.getUserId());
            if (user != null) {
                log.setUsername(user.getUsername());
                log.setRoleKey(user.getRoleKey());
            }
        }
        log.setMethod(request.getMethod());
        log.setPath(request.getPath());
        log.setAction(request.getAction());
        log.setRequestBody(request.getRequestBody());
        log.setStatusCode(request.getStatusCode());
        log.setErrorMsg(request.getErrorMsg());
        log.setIp(request.getIp());
        log.setDurationMs(request.getDurationMs());
        platformAuditService.save(log);
    }

    private static InternalMerchantUserVO toMerchantUserVO(MerchantUser user) {
        InternalMerchantUserVO vo = new InternalMerchantUserVO();
        vo.setId(user.getId());
        vo.setMerchantId(user.getMerchantId());
        vo.setUsername(user.getUsername());
        vo.setRoleKey(user.getRoleKey());
        vo.setStatus(user.getStatus());
        return vo;
    }

    private static InternalMerchantVO toMerchantVO(Merchant merchant) {
        if (merchant == null) {
            return null;
        }
        InternalMerchantVO vo = new InternalMerchantVO();
        vo.setId(merchant.getId());
        vo.setMerchantName(merchant.getMerchantName());
        vo.setStatus(merchant.getStatus());
        return vo;
    }

    private static InternalMemberVO toMemberVO(Member member) {
        InternalMemberVO vo = new InternalMemberVO();
        vo.setId(member.getId());
        vo.setNickname(member.getNickname());
        return vo;
    }
}
