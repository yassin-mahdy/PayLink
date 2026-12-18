package com.paylink.paylink.catalog.api;

import com.paylink.paylink.catalog.entity.BillerStore;
import com.paylink.paylink.catalog.persistence.BillerJpaRepository;
import com.paylink.paylink.catalog.persistence.JpaBillerStore;
import com.paylink.paylink.catalog.service.BillerCatalogService;
import com.paylink.paylink.catalog.service.DefaultBillerCatalogService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CatalogConfig {

    @Bean
    BillerStore billerStore(BillerJpaRepository repository) {
        return new JpaBillerStore(repository);
    }

    @Bean
    BillerCatalogService billerCatalogService(BillerStore store) {
        return new DefaultBillerCatalogService(store);
    }
}