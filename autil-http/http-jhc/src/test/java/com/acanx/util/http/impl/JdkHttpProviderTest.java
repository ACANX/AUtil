package com.acanx.util.http.impl;

import com.acanx.util.http.AbstractHttpProviderContractTest;
import com.acanx.util.http.HttpProvider;

/**
 * JdkHttpProvider 契约测试
 *
 * @author ACANX
 * @since 1.3.2
 */
class JdkHttpProviderTest extends AbstractHttpProviderContractTest {

    private final HttpProvider provider = new JdkHttpProvider();

    @Override
    protected HttpProvider provider() {
        return provider;
    }
}
