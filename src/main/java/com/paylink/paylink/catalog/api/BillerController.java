package com.paylink.paylink.catalog.api;

import com.paylink.paylink.audit.api.AuditLogWriter;
import com.paylink.paylink.catalog.entity.BillerService;
import com.paylink.paylink.catalog.entity.BillerStore;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Biller Catalog endpoints. */
@RestController
@RequestMapping("/api/v1/billers")
public class BillerController {

    private static final String AUDIT_TARGET_TYPE = "BILLER";

    public record CreateBillerRequest(
            String code, BigDecimal minAmount, BigDecimal maxAmount, List<String> requiredFields) {
    }

    public record UpdateBillerRequest(
            BigDecimal minAmount, BigDecimal maxAmount, List<String> requiredFields) {
    }

    public record BillerResponse(String code, boolean active) {
    }

    public record BillerDetailResponse(
            String code,
            boolean active,
            BigDecimal minAmount,
            BigDecimal maxAmount,
            List<String> requiredFields) {
    }

    private final BillerStore catalog;
    private final AuditLogWriter auditLogWriter;

    public BillerController(BillerStore catalog) {
        this(catalog, null);
    }

    @Autowired
    public BillerController(BillerStore catalog, AuditLogWriter auditLogWriter) {
        this.catalog = catalog;
        this.auditLogWriter = auditLogWriter;
    }

    @GetMapping
    public List<BillerResponse> listActive() {
        return catalog.activeBillers().stream().map(BillerController::toResponse).toList();
    }

    @GetMapping("/{code}")
    public BillerDetailResponse getOne(@PathVariable String code) {
        BillerService biller = catalog.find(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown biller code: " + code));
        return toDetailResponse(biller);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BillerResponse create(@RequestBody CreateBillerRequest request) {
        if (request.code() == null || request.code().isBlank()) {
            throw badRequest("code, minAmount and maxAmount are required");
        }
        validateLimitsAndFields(request.minAmount(), request.maxAmount(), request.requiredFields());
        BillerService biller = new BillerService(request.code(), request.minAmount(), request.maxAmount());
        if (request.requiredFields() != null) {
            request.requiredFields().forEach(biller::requireField);
        }
        try {
            catalog.add(biller);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        audit("BILLER_CREATED", biller.getCode(), "Biller created via catalog API");
        return toResponse(biller);
    }

    @PutMapping("/{code}")
    public BillerDetailResponse update(@PathVariable String code, @RequestBody UpdateBillerRequest request) {
        validateLimitsAndFields(request.minAmount(), request.maxAmount(), request.requiredFields());
        BillerService existing = catalog.find(code)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown biller code: " + code));
        BillerService updated = new BillerService(code, request.minAmount(), request.maxAmount());
        if (request.requiredFields() != null) {
            request.requiredFields().forEach(updated::requireField);
        }
        if (!existing.isActive()) {
            updated.disable();
        }
        try {
            catalog.update(updated);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
        audit("BILLER_UPDATED", code, "Biller updated via catalog API");
        return toDetailResponse(updated);
    }

    @PostMapping("/{code}/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disable(@PathVariable String code) {
        try {
            catalog.disable(code);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
        audit("BILLER_DISABLED", code, "Biller disabled via catalog API");
    }

    private void audit(String actionType, String billerCode, String reason) {
        if (auditLogWriter != null) {
            auditLogWriter.record(null, actionType, AUDIT_TARGET_TYPE, billerCode, reason);
        }
    }

    private static void validateLimitsAndFields(
            BigDecimal minAmount, BigDecimal maxAmount, List<String> requiredFields) {
        if (minAmount == null || maxAmount == null) {
            throw badRequest("minAmount and maxAmount are required");
        }
        if (minAmount.signum() < 0
                || maxAmount.signum() <= 0
                || minAmount.compareTo(maxAmount) > 0) {
            throw badRequest("amount limits must satisfy 0 <= minAmount <= maxAmount and maxAmount > 0");
        }
        if (requiredFields != null
                && requiredFields.stream().anyMatch(name -> name == null || name.isBlank())) {
            throw badRequest("requiredFields must not contain blank names");
        }
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static BillerResponse toResponse(BillerService biller) {
        return new BillerResponse(biller.getCode(), biller.isActive());
    }

    private static BillerDetailResponse toDetailResponse(BillerService biller) {
        return new BillerDetailResponse(
                biller.getCode(),
                biller.isActive(),
                biller.getMinAmount(),
                biller.getMaxAmount(),
                biller.getRequiredFields());
    }
}
