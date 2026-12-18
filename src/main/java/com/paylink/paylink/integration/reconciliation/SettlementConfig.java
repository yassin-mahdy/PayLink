package com.paylink.paylink.integration.reconciliation;

import com.paylink.paylink.integration.callback.PaymentOutcomeSink;
import com.paylink.paylink.integration.reconciliation.persistence.DiscrepancyRepository;
import com.paylink.paylink.integration.reconciliation.persistence.JpaDiscrepancyLog;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SettlementConfig {

    /** Temporary: knows no payments until Payments publishes a real lookup. */
    @Bean
    PaymentStatusLookup paymentStatusLookup() {
        return reference -> Optional.empty();
    }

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
