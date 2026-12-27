package com.aolo.agent.agent;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpLogic;
import com.aolo.agent.auth.PlatformPermissionChecker;
import com.aolo.agent.llm.LlmClient;
import com.aolo.agent.provider.ProviderRequest;
import com.aolo.agent.provider.ProviderService;
import com.aolo.agent.provider.ProviderView;
import com.aolo.agent.web.R;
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
 * 平台端模型接入管理（模型厂商增删改查、启停、测试连接），需 platform:agent:provider:manage 权限。
 */
@RestController
@RequestMapping("/api/platform/agent/providers")
public class PlatformAgentProviderController {

    private static final String REQUIRED_PERMISSION = "platform:agent:provider:manage";

    private final ProviderService providerService;
    private final PlatformPermissionChecker permissionChecker;
    private final StpLogic platformStpLogic;

    public PlatformAgentProviderController(ProviderService providerService, PlatformPermissionChecker permissionChecker,
                                           @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.providerService = providerService;
        this.permissionChecker = permissionChecker;
        this.platformStpLogic = platformStpLogic;
    }

    private void requirePermission() {
        Long userId = platformStpLogic.getLoginIdAsLong();
        if (!permissionChecker.hasPermission(userId, REQUIRED_PERMISSION)) {
            throw new NotPermissionException(REQUIRED_PERMISSION, "platform");
        }
    }

    @GetMapping
    public R<List<ProviderView>> list() {
        requirePermission();
        return R.ok(providerService.list());
    }

    @PostMapping
    public R<ProviderView> create(@RequestBody ProviderRequest request) {
        requirePermission();
        return R.ok(providerService.create(request));
    }

    @PutMapping("/{id}")
    public R<ProviderView> update(@PathVariable long id, @RequestBody ProviderRequest request) {
        requirePermission();
        return R.ok(providerService.update(id, request));
    }

    @PostMapping("/{id}/toggle")
    public R<ProviderView> toggle(@PathVariable long id) {
        requirePermission();
        return R.ok(providerService.toggle(id));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable long id) {
        requirePermission();
        providerService.delete(id);
        return R.ok();
    }

    @PostMapping("/{id}/test")
    public R<LlmClient.TestResult> test(@PathVariable long id) {
        requirePermission();
        return R.ok(providerService.test(id));
    }
}
