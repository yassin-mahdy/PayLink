package com.paylink.paylink.catalog.persistence;

import com.paylink.paylink.catalog.entity.BillerService;
import com.paylink.paylink.catalog.entity.BillerStore;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

/**
 * Billers kept in the billers, biller_services and biller_service_inputs tables (migration V1).
 * The REST API does not carry a name, protocol, processing mode or service code yet, so each
 * biller gets one service with the defaults below. Confirm these values with the Payments owner.
 */
@Transactional
public class JpaBillerStore implements BillerStore {

    static final String ACTIVE = "ACTIVE";
    static final String DISABLED = "DISABLED";
    static final String DEFAULT_PROTOCOL = "REST";
    static final String DEFAULT_PROCESSING_MODE = "SYNC";
    static final String DEFAULT_SERVICE_CODE = "DEFAULT";
    static final String DEFAULT_SERVICE_TYPE = "BILL_PAYMENT";
    static final String DEFAULT_INPUT_TYPE = "TEXT";

    private final BillerJpaRepository repository;

    public JpaBillerStore(BillerJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public void add(BillerService biller) {
        if (repository.existsByCode(biller.getCode())) {
            throw alreadyExists(biller.getCode());
        }
        try {
            repository.saveAndFlush(toEntity(biller));
        } catch (DataIntegrityViolationException e) {
            throw alreadyExists(biller.getCode());
        }
    }

    @Override
    public void update(BillerService biller) {
        BillerEntity entity = repository.findByCode(biller.getCode())
                .orElseThrow(() -> new IllegalArgumentException("Unknown biller code: " + biller.getCode()));
        BillerServiceEntity service = entity.getServices().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Biller has no service: " + entity.getCode()));
        service.setMinimumAmount(biller.getMinAmount());
        service.setMaximumAmount(biller.getMaxAmount());
        service.getInputs().clear();
        int order = 1;
        for (String field : new LinkedHashSet<>(biller.getRequiredFields())) {
            service.addInput(new BillerServiceInputEntity(service, field, field, DEFAULT_INPUT_TYPE, true, order++));
        }
        repository.saveAndFlush(entity);
    }

    @Override
    public Optional<BillerService> find(String code) {
        return repository.findByCode(code).map(this::toDomain);
    }

    @Override
    public void disable(String code) {
        BillerEntity biller = repository.findByCode(code)
                .orElseThrow(() -> new IllegalArgumentException("Unknown biller code: " + code));
        biller.setStatus(DISABLED);
        biller.getServices().forEach(service -> service.setActive(false));
    }

    @Override
    public List<BillerService> activeBillers() {
        return repository.findByStatusOrderByIdAsc(ACTIVE).stream().map(this::toDomain).toList();
    }

    private static IllegalArgumentException alreadyExists(String code) {
        return new IllegalArgumentException("Biller code already exists: " + code);
    }

    private BillerEntity toEntity(BillerService biller) {
        String status = biller.isActive() ? ACTIVE : DISABLED;
        BillerEntity entity = new BillerEntity(biller.getCode(), biller.getCode(), DEFAULT_PROTOCOL,
                DEFAULT_PROCESSING_MODE, status, LocalDateTime.now());
        BillerServiceEntity service = new BillerServiceEntity(entity, DEFAULT_SERVICE_CODE,
                DEFAULT_SERVICE_TYPE, biller.getMinAmount(), biller.getMaxAmount(), biller.isActive());
        int order = 1;
        for (String field : new LinkedHashSet<>(biller.getRequiredFields())) {
            service.addInput(new BillerServiceInputEntity(service, field, field, DEFAULT_INPUT_TYPE, true, order++));
        }
        entity.addService(service);
        return entity;
    }

    private BillerService toDomain(BillerEntity entity) {
        BillerServiceEntity service = entity.getServices().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Biller has no service: " + entity.getCode()));
        BillerService biller = new BillerService(entity.getCode(), service.getMinimumAmount(),
                service.getMaximumAmount());
        service.getInputs().stream()
                .filter(BillerServiceInputEntity::isRequired)
                .forEach(input -> biller.requireField(input.getInputName()));
        if (!ACTIVE.equals(entity.getStatus()) || !service.isActive()) {
            biller.disable();
        }
        return biller;
    }
}
