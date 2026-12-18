package com.paylink.paylink.catalog.api;

import com.paylink.paylink.catalog.entity.BillerStore;
import com.paylink.paylink.catalog.persistence.BillerJpaRepository;
import com.paylink.paylink.catalog.persistence.JpaBillerStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CatalogConfig {

    @Bean
    BillerStore billerStore(BillerJpaRepository repository) {
        return new JpaBillerStore(repository);
    }
}