package com.paylink.paylink.catalog.api;

import com.paylink.paylink.catalog.entity.BillerCatalog;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CatalogConfig {

    @Bean
    BillerCatalog billerCatalog() {
        return new BillerCatalog();
    }
}
