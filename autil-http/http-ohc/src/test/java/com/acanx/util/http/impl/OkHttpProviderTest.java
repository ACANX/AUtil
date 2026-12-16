package com.acanx.util.http.impl;

import com.acanx.util.http.AbstractHttpProviderContractTest;
import com.acanx.util.http.HttpProvider;

/**
 * OkHttpProvider 契约测试
 *
 * @author ACANX
 * @since 1.3.2
 */
class OkHttpProviderTest extends AbstractHttpProviderContractTest {

    private final HttpProvider provider = new OkHttpProvider();

    @Override
    protected HttpProvider provider() {
        return provider;
    }
}
