package com.paylink.paylink.integration.adapter;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers every biller adapter and the factory that picks one by biller code.
 *
 * To add a new biller (hard case 8), add one more @Bean method here. The factory and the
 * existing adapters are not touched, because the factory receives every BillerAdapter bean.
 *
 * ElectroCo runs on API v2 (change request). ElectroCoAdapter (v1) stays in the code base but is
 * not registered, because two adapters cannot share the ELECTROCO code. To go back to v1 for a
 * rollback, register ElectroCoAdapter here instead of ElectroCoV2Adapter.
 *
 * The URLs have local defaults that match the mock servers in the mocks folder (ElectroCo 9001,
 * AquaCo 9002, TopUpNet 9003). They are placeholders until real billers exist, and they can be
 * overridden with the paylink.billers.* properties or environment variables.
 */
@Configuration
public class BillerAdapterConfig {

    /**
     * The secret signs every ElectroCo v2 request. The default is only for local development and
     * the mock server. Real deployments set paylink.billers.electroco.secret (or the environment
     * variable PAYLINK_BILLERS_ELECTROCO_SECRET).
     */
    @Bean
    ElectroCoV2Adapter electroCoAdapter(
            @Value("${paylink.billers.electroco.base-url:http://localhost:9001}") String baseUrl,
            @Value("${paylink.billers.electroco.secret:dev-secret}") String secret) {
        return new ElectroCoV2Adapter(baseUrl, secret);
    }

    @Bean
    TopUpNetAdapter topUpNetAdapter(
            @Value("${paylink.billers.topupnet.base-url:http://localhost:9003}") String baseUrl) {
        return new TopUpNetAdapter(baseUrl);
    }

    @Bean
    AquaCoAdapter aquaCoAdapter(
            @Value("${paylink.billers.aquaco.base-url:http://localhost:9002}") String baseUrl) {
        return new AquaCoAdapter(baseUrl);
    }

    @Bean
    BillerAdapterFactory billerAdapterFactory(List<BillerAdapter> adapters) {
        return new BillerAdapterFactory(adapters);
    }
}
