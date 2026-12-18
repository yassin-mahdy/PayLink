package com.paylink.paylink.integration.reconciliation;

import com.paylink.paylink.integration.callback.PaymentOutcomeSink;
import com.paylink.paylink.integration.reconciliation.persistence.DiscrepancyRepository;
import com.paylink.paylink.integration.reconciliation.persistence.JpaDiscrepancyLog;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SettlementConfig {

    @Bean
    DiscrepancyLog discrepancyLog(DiscrepancyRepository repository) {
        return new JpaDiscrepancyLog(repository);
    }

    @Bean
    SettlementImporter settlementImporter(
            PaymentStatusLookup lookup, PaymentOutcomeSink sink, DiscrepancyLog log) {
        return new SettlementImporter(
                new SettlementCsvParser(), new Reconciler(lookup, sink, log));
    }
}
