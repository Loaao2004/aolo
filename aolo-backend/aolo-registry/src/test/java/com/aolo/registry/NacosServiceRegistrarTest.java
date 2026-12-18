package com.aolo.registry;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 4.2：自注册组件纯逻辑单测（不依赖运行中的 Nacos）。
 */
class NacosServiceRegistrarTest {

    @Test
    void resolveIpUsesConfiguredValueFirst() {
        assertEquals("10.0.0.8", NacosServiceRegistrar.resolveIp(" 10.0.0.8 "));
    }

    @Test
    void resolveIpFallsBackToAutoDetectedAddress() {
        String ip = NacosServiceRegistrar.resolveIp("");
        assertFalse(ip.isBlank());
        assertTrue(ip.matches("[0-9a-fA-F:.]+"), "应返回合法 IP 字面量: " + ip);
    }

    @Test
    void serviceNameDefaultsToSpringApplicationName() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.application.name", "aolo-account-service")
                .withProperty("server.port", "8084");
        NacosRegistryProperties properties = new NacosRegistryProperties();
        NacosServiceRegistrar registrar = new NacosServiceRegistrar(properties, environment);
        assertEquals("aolo-account-service", registrar.serviceName());
        assertEquals(8084, registrar.resolvePort());
    }

    @Test
    void explicitServiceNameAndPortOverrideEnvironment() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.application.name", "aolo-account-service")
                .withProperty("server.port", "8084");
        NacosRegistryProperties properties = new NacosRegistryProperties();
        properties.setServiceName("custom-service");
        properties.setPort(9001);
        NacosServiceRegistrar registrar = new NacosServiceRegistrar(properties, environment);
        assertEquals("custom-service", registrar.serviceName());
        assertEquals(9001, registrar.resolvePort());
    }

    @Test
    void disabledRegistrarDoesNotStartBackgroundThread() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.application.name", "aolo-test");
        NacosRegistryProperties properties = new NacosRegistryProperties();
        properties.setEnabled(false);
        NacosServiceRegistrar registrar = new NacosServiceRegistrar(properties, environment);
        registrar.start();
        assertFalse(registrar.isRunning());
        registrar.stop();
        assertFalse(registrar.isRunning());
    }

    @Test
    void registerDisabledAlsoSkipsStart() {
        MockEnvironment environment = new MockEnvironment();
        NacosRegistryProperties properties = new NacosRegistryProperties();
        properties.setEnabled(true);
        properties.setRegisterEnabled(false);
        NacosServiceRegistrar registrar = new NacosServiceRegistrar(properties, environment);
        registrar.start();
        assertFalse(registrar.isRunning());
        registrar.stop();
    }
}
