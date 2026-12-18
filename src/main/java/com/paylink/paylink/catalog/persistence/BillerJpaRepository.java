package com.paylink.paylink.catalog.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillerJpaRepository extends JpaRepository<BillerEntity, Long> {

    Optional<BillerEntity> findByCode(String code);

    boolean existsByCode(String code);

    List<BillerEntity> findByStatusOrderByIdAsc(String status);
}