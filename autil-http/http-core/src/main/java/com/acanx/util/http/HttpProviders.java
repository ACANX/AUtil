package com.acanx.util.http;

import com.acanx.annotation.Alpha;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * HTTP SPI 装载与选择器
 *
 * <p>通过 {@link ServiceLoader} 加载 {@link HttpProvider} 实现，按以下顺序确定选中实现：</p>
 * <ol>
 *     <li>系统属性 {@code autil.http.provider} 显式指定（提供者名称或实现类全限定名）</li>
 *     <li>优先级降序（{@link HttpProvider#getPriority()}）</li>
 *     <li>实现类全限定名升序兜底，保证顺序确定、可复现</li>
 * </ol>
 *
 * <p>解析结果缓存为单例；未引入任何实现模块时抛出 {@link IllegalStateException}。
 * 测试场景可调用 {@link #reload()} 重置缓存。</p>
 *
 * @author ACANX
 * @since 1.3.2
 */
@Alpha
public final class HttpProviders {

    /** 显式指定提供者的系统属性名 */
    public static final String PROVIDER_PROPERTY = "autil.http.provider";

    /** 提供者加载失败次数上限，避免极端情况下迭代异常导致死循环 */
    private static final int MAX_LOAD_FAILURES = 64;

    private static final Logger LOGGER = Logger.getLogger(HttpProviders.class.getName());

    private static final Object LOCK = new Object();

    private static volatile HttpProvider selected;

    private static volatile List<HttpProvider> cachedAvailable;

    private static volatile HttpClientConfig defaultConfig;

    /**
     * 私有构造：工具类，禁止实例化
     */
    private HttpProviders() {
        // 工具类，禁止实例化
    }

    /**
     * 获取当前选中的提供者
     *
     * @return 提供者
     * @throws IllegalStateException 未找到任何可用的 HTTP 提供者
     * @throws HttpException         显式指定的提供者不可用或不存在
     */
    public static HttpProvider get() {
        HttpProvider provider = selected;
        if (provider == null) {
            synchronized (LOCK) {
                provider = selected;
                if (provider == null) {
                    provider = resolve();
                    selected = provider;
                }
            }
        }
        return provider;
    }

    /**
     * 获取全部可用的提供者（已按优先级与类名排序）
     *
     * @return 不可变的提供者列表
     */
    public static List<HttpProvider> availableProviders() {
        List<HttpProvider> providers = cachedAvailable;
        if (providers == null) {
            synchronized (LOCK) {
                providers = cachedAvailable;
                if (providers == null) {
                    providers = loadAvailable();
                    cachedAvailable = providers;
                }
            }
        }
        return providers;
    }

    /**
     * 重置缓存（仅用于测试场景）
     */
    public static void reload() {
        synchronized (LOCK) {
            selected = null;
            cachedAvailable = null;
        }
    }

    /**
     * 设置全局默认配置并下发到当前全部可用提供者
     *
     * @param config 客户端配置，可为 null 表示恢复默认配置
     */
    public static void setDefaultConfig(HttpClientConfig config) {
        defaultConfig = config;
        for (HttpProvider provider : availableProviders()) {
            configureQuietly(provider, config);
        }
    }

    /**
     * 获取全局默认配置
     *
     * @return 客户端配置，未设置时返回 null
     */
    public static HttpClientConfig getDefaultConfig() {
        return defaultConfig;
    }

    /**
     * 加载可用提供者并排序
     *
     * @return 不可变的提供者列表
     */
    private static List<HttpProvider> loadAvailable() {
        List<HttpProvider> providers = new ArrayList<>();
        collectAvailable(providers);
        providers.sort(Comparator.comparingInt(HttpProvider::getPriority).reversed()
                .thenComparing(provider -> provider.getClass().getName()));
        HttpClientConfig config = defaultConfig;
        if (config != null) {
            for (HttpProvider provider : providers) {
                configureQuietly(provider, config);
            }
        }
        return Collections.unmodifiableList(providers);
    }

    /**
     * 通过 ServiceLoader 收集可用提供者
     *
     * @param providers 收集结果容器
     */
    private static void collectAvailable(List<HttpProvider> providers) {
        Iterator<HttpProvider> iterator = ServiceLoader.load(HttpProvider.class).iterator();
        int failures = 0;
        boolean hasMore = true;
        while (hasMore && failures < MAX_LOAD_FAILURES) {
            try {
                if (!iterator.hasNext()) {
                    hasMore = false;
                } else {
                    addIfAvailable(iterator.next(), providers);
                }
            } catch (ServiceConfigurationError e) {
                failures++;
                LOGGER.log(Level.FINE, "加载HTTP提供者失败，已跳过", e);
            } catch (Exception e) {
                failures++;
                LOGGER.log(Level.FINE, "探测HTTP提供者失败，已跳过", e);
            }
        }
    }

    /**
     * 可用时加入提供者列表
     *
     * @param provider  提供者
     * @param providers 收集结果容器
     */
    private static void addIfAvailable(HttpProvider provider, List<HttpProvider> providers) {
        if (provider.isAvailable()) {
            LOGGER.info(() -> "[SPI][com.acanx.util.http.HttpProvider] " + provider.getProviderName());
            providers.add(provider);
        }
    }

    /**
     * 解析选中的提供者
     *
     * @return 提供者
     */
    private static HttpProvider resolve() {
        List<HttpProvider> providers = availableProviders();
        String explicit = System.getProperty(PROVIDER_PROPERTY);
        if (explicit != null && !explicit.isBlank()) {
            String target = explicit.trim();
            for (HttpProvider provider : providers) {
                if (target.equals(provider.getProviderName()) || target.equals(provider.getClass().getName())) {
                    LOGGER.info(() -> "启用HTTP工具服务提供者:" + provider.getProviderName());
                    return provider;
                }
            }
            throw new HttpException("未找到指定的 HTTP 提供者: " + target
                    + "（可选: " + describe(providers) + "）");
        }
        if (providers.isEmpty()) {
            throw new IllegalStateException("没有找到可用的HTTP提供者.请至少添加一种实现"
                    + "(http-jhc / http-ahc / http-ohc)");
        }
        HttpProvider provider = providers.get(0);
        LOGGER.info(() -> "启用HTTP工具服务提供者:" + provider.getProviderName());
        return provider;
    }

    /**
     * 描述可用提供者（用于异常信息）
     *
     * @param providers 提供者列表
     * @return 描述文本
     */
    private static String describe(List<HttpProvider> providers) {
        if (providers.isEmpty()) {
            return "无";
        }
        StringBuilder sb = new StringBuilder();
        for (HttpProvider provider : providers) {
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            sb.append(provider.getProviderName());
        }
        return sb.toString();
    }

    /**
     * 应用配置，忽略单个实现的配置异常
     *
     * @param provider 提供者
     * @param config   配置
     */
    private static void configureQuietly(HttpProvider provider, HttpClientConfig config) {
        try {
            provider.configure(config);
        } catch (RuntimeException ignored) {
            // 单个实现配置失败不影响其余实现
        }
    }
}
