package com.aolo.agent.provider;

import com.aolo.agent.llm.LlmClient;
import com.aolo.agent.web.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.List;

/**
 * 模型厂商配置业务：校验、Key 加密、列表掩码、测试连接。
 */
@Slf4j
@Service
public class ProviderService {

    private final ProviderRepository repository;
    private final ApiKeyCipher apiKeyCipher;
    private final LlmClient llmClient;
    private final ProviderHealthTracker healthTracker;

    public ProviderService(ProviderRepository repository, ApiKeyCipher apiKeyCipher, LlmClient llmClient,
                           ProviderHealthTracker healthTracker) {
        this.repository = repository;
        this.apiKeyCipher = apiKeyCipher;
        this.llmClient = llmClient;
        this.healthTracker = healthTracker;
    }

    public List<ProviderView> list() {
        return repository.findAll().stream().map(ProviderView::from).toList();
    }

    public ProviderView create(ProviderRequest req) {
        Provider p = new Provider();
        applyFields(p, req);
        String apiKey = req.getApiKey() == null ? "" : req.getApiKey().trim();
        if (apiKey.isEmpty()) {
            throw new BizException(400, "请填写 API Key");
        }
        if (apiKey.length() > 512) {
            throw new BizException(400, "API Key 过长");
        }
        p.setApiKeyCipher(apiKeyCipher.encrypt(apiKey));
        p.setApiKeyLast4(ApiKeyCipher.last4(apiKey));
        long id = repository.insert(p);
        return ProviderView.from(require(id));
    }

    public ProviderView update(long id, ProviderRequest req) {
        Provider p = require(id);
        applyFields(p, req);
        String apiKey = req.getApiKey() == null ? "" : req.getApiKey().trim();
        if (!apiKey.isEmpty()) {
            if (apiKey.length() > 512) {
                throw new BizException(400, "API Key 过长");
            }
            p.setApiKeyCipher(apiKeyCipher.encrypt(apiKey));
            p.setApiKeyLast4(ApiKeyCipher.last4(apiKey));
        }
        repository.update(p);
        healthTracker.reset(id);
        return ProviderView.from(require(id));
    }

    public ProviderView toggle(long id) {
        Provider p = require(id);
        repository.updateEnabled(id, !p.isEnabled());
        healthTracker.reset(id);
        return ProviderView.from(require(id));
    }

    public void delete(long id) {
        require(id);
        repository.delete(id);
        healthTracker.reset(id);
    }

    public LlmClient.TestResult test(long id) {
        Provider p = require(id);
        String apiKey = apiKeyCipher.decrypt(p.getApiKeyCipher());
        return llmClient.testConnection(p, apiKey);
    }

    public Provider require(long id) {
        return repository.findById(id).orElseThrow(() -> new BizException(404, "模型厂商不存在"));
    }

    public List<Provider> enabledProviders() {
        return repository.findAll().stream().filter(Provider::isEnabled).toList();
    }

    public String decryptKey(Provider provider) {
        return apiKeyCipher.decrypt(provider.getApiKeyCipher());
    }

    private void applyFields(Provider p, ProviderRequest req) {
        String name = trim(req.getName());
        String baseUrl = normalizeBaseUrl(req.getBaseUrl());
        String model = trim(req.getModel());
        if (name.isEmpty() || name.length() > 64) {
            throw new BizException(400, "名称长度需为 1～64 个字符");
        }
        if (baseUrl.length() > 255 || !isHttpUrl(baseUrl)) {
            throw new BizException(400, "Base URL 需为合法的 http/https 地址");
        }
        if (model.isEmpty() || model.length() > 128) {
            throw new BizException(400, "模型名称长度需为 1～128 个字符");
        }
        int weight = req.getWeight() == null ? (p.getId() == null ? 1 : p.getWeight()) : req.getWeight();
        if (weight < 1 || weight > 10) {
            throw new BizException(400, "权重需在 1～10 之间");
        }
        int timeoutMs = req.getTimeoutMs() == null ? (p.getId() == null ? 30000 : p.getTimeoutMs()) : req.getTimeoutMs();
        if (timeoutMs < 1000 || timeoutMs > 120000) {
            throw new BizException(400, "超时时间需在 1000～120000 毫秒之间");
        }
        p.setName(name);
        p.setBaseUrl(baseUrl);
        p.setModel(model);
        p.setWeight(weight);
        p.setTimeoutMs(timeoutMs);
        p.setEnabled(req.getEnabled() == null ? (p.getId() == null || p.isEnabled()) : req.getEnabled());
        p.setSortOrder(req.getSortOrder() == null ? (p.getId() == null ? 0 : p.getSortOrder()) : req.getSortOrder());
        if (p.getSortOrder() < 0 || p.getSortOrder() > 9999) {
            throw new BizException(400, "排序需在 0～9999 之间");
        }
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static String normalizeBaseUrl(String raw) {
        String value = trim(raw);
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private static boolean isHttpUrl(String value) {
        try {
            URI uri = URI.create(value);
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && !uri.getHost().isBlank();
        } catch (Exception e) {
            return false;
        }
    }
}
