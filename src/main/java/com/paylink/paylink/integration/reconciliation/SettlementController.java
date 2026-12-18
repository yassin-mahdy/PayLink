package com.paylink.paylink.integration.reconciliation;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Uploads the text of a biller settlement file (hard case 7).
 * It reports mismatches only: it never changes a payment status.
 */
@RestController
@RequestMapping("/api/v1/reconciliation")
public class SettlementController {

    private final SettlementImporter importer;

    public SettlementController(SettlementImporter importer) {
        this.importer = importer;
    }

    @PostMapping(value = "/settlements", consumes = "text/plain")
    public SettlementImportResult upload(@RequestBody(required = false) String csv) {
        return importer.importFile(csv);
    }
}
