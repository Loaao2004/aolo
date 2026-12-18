package com.aolo.registry;

import com.alibaba.nacos.api.NacosFactory;
import com.alibaba.nacos.api.PropertyKeyConst;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.env.Environment;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Phase 4.2：Nacos 服务自注册（SmartLifecycle，后台线程异步注册）。
 * <ul>
 *   <li>启动后向 Nacos 单机注册当前服务临时实例（ephemeral=true，心跳由 nacos-client 维护）；</li>
 *   <li>注册失败按 retryInterval 重试并打 warn 日志，<b>不阻塞、不阻断应用启动</b>（Nacos 不可用时业务仍可启动并对外提供接口）；</li>
 *   <li>注册成功后按 reRegisterInterval 幂等续报，兜底 Nacos 重启/断连后的自动恢复注册；</li>
 *   <li>应用关闭时注销实例并关闭客户端；不把 Nacos 纳入服务健康检查。</li>
 * </ul>
 */
@Slf4j
public class NacosServiceRegistrar implements SmartLifecycle {

    private static final String DEFAULT_CLUSTER = "DEFAULT";

    private final NacosRegistryProperties properties;
    private final Environment environment;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean registered = new AtomicBoolean(false);

    private volatile ExecutorService executor;
    private volatile NamingService namingService;
    private volatile Instance instance;
    private volatile long lastRegisterAt;

    public NacosServiceRegistrar(NacosRegistryProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @Override
    public void start() {
        if (!properties.isEnabled() || !properties.isRegisterEnabled()) {
            return;
        }
        if (!running.compareAndSet(false, true)) {
            return;
        }
        executor = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "nacos-registrar");
            thread.setDaemon(true);
            return thread;
        });
        executor.submit(this::registrationLoop);
        log.info("Nacos 自注册已启动: service={} server={} group={}",
                serviceName(), properties.getServerAddr(), properties.getGroup());
    }

    private void registrationLoop() {
        while (running.get()) {
            try {
                ensureRegistered();
            } catch (Exception e) {
                closeClient();
                log.warn("Nacos 注册失败，{} 后重试: service={} server={} err={}",
                        properties.getRetryInterval(), serviceName(), properties.getServerAddr(), e.toString());
            }
            try {
                Thread.sleep(Math.max(500L, properties.getRetryInterval().toMillis()));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void ensureRegistered() throws Exception {
        long now = System.currentTimeMillis();
        if (namingService == null) {
            namingService = NacosFactory.createNamingService(clientProperties());
            instance = buildInstance(resolveIp(properties.getIp()), resolvePort());
        }
        if (!registered.get() || now - lastRegisterAt >= reRegisterMillis()) {
            namingService.registerInstance(serviceName(), properties.getGroup(), instance);
            lastRegisterAt = now;
            if (registered.compareAndSet(false, true)) {
                log.info("Nacos 注册成功: service={} instance={}:{} group={} server={}",
                        serviceName(), instance.getIp(), instance.getPort(), properties.getGroup(), properties.getServerAddr());
            }
        }
    }

    @Override
    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        ExecutorService currentExecutor = executor;
        executor = null;
        if (currentExecutor != null) {
            currentExecutor.shutdownNow();
            try {
                currentExecutor.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        NamingService currentNaming = namingService;
        Instance currentInstance = instance;
        if (currentNaming != null) {
            if (registered.compareAndSet(true, false) && currentInstance != null) {
                try {
                    currentNaming.deregisterInstance(serviceName(), properties.getGroup(), currentInstance);
                    log.info("Nacos 注销成功: service={} instance={}:{}",
                            serviceName(), currentInstance.getIp(), currentInstance.getPort());
                } catch (Exception e) {
                    log.warn("Nacos 注销失败: service={} err={}", serviceName(), e.toString());
                }
            }
            try {
                currentNaming.shutDown();
            } catch (Exception ignored) {
                // 关闭阶段忽略客户端关闭异常
            }
        }
        namingService = null;
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public int getPhase() {
        // 默认最高 phase：Web 容器就绪后再启动注册线程
        return SmartLifecycle.DEFAULT_PHASE;
    }

    private void closeClient() {
        registered.set(false);
        NamingService current = namingService;
        namingService = null;
        if (current != null) {
            try {
                current.shutDown();
            } catch (Exception ignored) {
                // 重试前关闭旧客户端，忽略异常
            }
        }
    }

    private Properties clientProperties() {
        Properties props = new Properties();
        props.put(PropertyKeyConst.SERVER_ADDR, properties.getServerAddr());
        String namespace = properties.getNamespace();
        if (namespace != null && !namespace.isBlank() && !"public".equalsIgnoreCase(namespace.trim())) {
            props.put(PropertyKeyConst.NAMESPACE, namespace.trim());
        }
        if (properties.getUsername() != null && !properties.getUsername().isBlank()) {
            props.put(PropertyKeyConst.USERNAME, properties.getUsername());
            props.put(PropertyKeyConst.PASSWORD, properties.getPassword() == null ? "" : properties.getPassword());
        }
        return props;
    }

    private Instance buildInstance(String ip, int port) {
        Instance target = new Instance();
        target.setIp(ip);
        target.setPort(port);
        target.setServiceName(serviceName());
        target.setClusterName(DEFAULT_CLUSTER);
        target.setWeight(1.0d);
        target.setEnabled(true);
        target.setHealthy(true);
        target.setEphemeral(true);
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("app", serviceName());
        metadata.put("startTime", String.valueOf(System.currentTimeMillis()));
        String profile = environment.getProperty("spring.profiles.active", "");
        if (!profile.isBlank()) {
            metadata.put("profile", profile);
        }
        target.setMetadata(metadata);
        return target;
    }

    String serviceName() {
        String configured = properties.getServiceName();
        if (configured != null && !configured.isBlank()) {
            return configured.trim();
        }
        return environment.getProperty("spring.application.name", "aolo-service");
    }

    int resolvePort() {
        if (properties.getPort() > 0) {
            return properties.getPort();
        }
        Integer serverPort = environment.getProperty("server.port", Integer.class);
        return serverPort != null && serverPort > 0 ? serverPort : 8080;
    }

    private long reRegisterMillis() {
        return Math.max(1000L, properties.getReRegisterInterval().toMillis());
    }

    /**
     * 解析注册 IP：优先配置值；否则取本机主机名解析出的非回环 IPv4（Docker 容器内即容器 IP）；
     * 再退化为枚举非回环站点本地 IPv4；最终回退 127.0.0.1。
     */
    static String resolveIp(String configured) {
        if (configured != null && !configured.isBlank()) {
            return configured.trim();
        }
        try {
            InetAddress local = InetAddress.getLocalHost();
            if (local instanceof Inet4Address && !local.isLoopbackAddress()) {
                return local.getHostAddress();
            }
        } catch (Exception ignored) {
            // 主机名解析失败时继续枚举网卡
        }
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface nic = interfaces.nextElement();
                if (!nic.isUp() || nic.isLoopback()) {
                    continue;
                }
                Enumeration<InetAddress> addresses = nic.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (address instanceof Inet4Address && !address.isLoopbackAddress() && address.isSiteLocalAddress()) {
                        return address.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
            // 网卡枚举失败时回退 loopback
        }
        return "127.0.0.1";
    }
}
