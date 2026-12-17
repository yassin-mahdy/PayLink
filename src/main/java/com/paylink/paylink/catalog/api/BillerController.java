package com.paylink.paylink.catalog.api;

import com.paylink.paylink.catalog.entity.BillerCatalog;
import com.paylink.paylink.catalog.entity.BillerService;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Biller Catalog endpoints. The list is kept in memory until the database arrives. */
@RestController
@RequestMapping("/api/v1/billers")
public class BillerController {

    public record CreateBillerRequest(
            String code, BigDecimal minAmount, BigDecimal maxAmount, List<String> requiredFields) {
    }

    public record BillerResponse(String code, boolean active) {
    }

    private final BillerCatalog catalog;

    public BillerController(BillerCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<BillerResponse> listActive() {
        return catalog.activeBillers().stream().map(BillerController::toResponse).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BillerResponse create(@RequestBody CreateBillerRequest request) {
        if (request.code() == null || request.code().isBlank()
                || request.minAmount() == null || request.maxAmount() == null) {
            throw badRequest("code, minAmount and maxAmount are required");
        }
        if (request.minAmount().signum() < 0
                || request.maxAmount().signum() <= 0
                || request.minAmount().compareTo(request.maxAmount()) > 0) {
            throw badRequest("amount limits must satisfy 0 <= minAmount <= maxAmount and maxAmount > 0");
        }
        if (request.requiredFields() != null
                && request.requiredFields().stream().anyMatch(name -> name == null || name.isBlank())) {
            throw badRequest("requiredFields must not contain blank names");
        }
        BillerService biller = new BillerService(request.code(), request.minAmount(), request.maxAmount());
        if (request.requiredFields() != null) {
            request.requiredFields().forEach(biller::requireField);
        }
        try {
            catalog.add(biller);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        return toResponse(biller);
    }

    @PostMapping("/{code}/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disable(@PathVariable String code) {
        try {
            catalog.disable(code);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static BillerResponse toResponse(BillerService biller) {
        return new BillerResponse(biller.getCode(), biller.isActive());
    }
}
