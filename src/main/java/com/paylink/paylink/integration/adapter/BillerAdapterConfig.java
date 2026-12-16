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
 * The URLs have local defaults. They are placeholders until the Student Brief gives the real ones,
 * and they can be overridden with the paylink.billers.* properties or environment variables.
 */
@Configuration
public class BillerAdapterConfig {

    @Bean
    ElectroCoAdapter electroCoAdapter(
            @Value("${paylink.billers.electroco.base-url:http://localhost:9001}") String baseUrl) {
        return new ElectroCoAdapter(baseUrl);
    }

    @Bean
    TopUpNetAdapter topUpNetAdapter(
            @Value("${paylink.billers.topupnet.base-url:http://localhost:9002}") String baseUrl) {
        return new TopUpNetAdapter(baseUrl);
    }

    @Bean
    AquaCoAdapter aquaCoAdapter(
            @Value("${paylink.billers.aquaco.base-url:http://localhost:9003}") String baseUrl) {
        return new AquaCoAdapter(baseUrl);
    }

    @Bean
    BillerAdapterFactory billerAdapterFactory(List<BillerAdapter> adapters) {
        return new BillerAdapterFactory(adapters);
    }
}
