package com.paylink.paylink.integration.reconciliation;

import com.paylink.paylink.integration.callback.PaymentOutcomeSink;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SettlementConfig {

    private static final Logger LOG = LoggerFactory.getLogger(SettlementConfig.class);

    /** Temporary: knows no payments until Payments publishes a real lookup. */
    @Bean
    PaymentStatusLookup paymentStatusLookup() {
        return reference -> Optional.empty();
    }

    /** Temporary: logs mismatches until there is a place for a person to review them. */
    @Bean
    DiscrepancyLog discrepancyLog() {
        return discrepancy -> LOG.warn("Settlement discrepancy for {}: {} - {}",
                discrepancy.paymentReference(), discrepancy.reason(), discrepancy.message());
    }

    @Bean
    SettlementImporter settlementImporter(
            PaymentStatusLookup lookup, PaymentOutcomeSink sink, DiscrepancyLog log) {
        return new SettlementImporter(
                new SettlementCsvParser(), new Reconciler(lookup, sink, log));
    }
}
