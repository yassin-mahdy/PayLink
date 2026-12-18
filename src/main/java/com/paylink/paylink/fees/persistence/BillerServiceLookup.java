package com.paylink.paylink.fees.persistence;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BillerServiceLookup {

    private static final String FIND_ACTIVE_SERVICES = """
            SELECT b.biller_id, bs.service_id, bs.is_active
            FROM billers b
            JOIN biller_services bs ON bs.biller_id = b.biller_id
            WHERE b.biller_code = ?
              AND b.biller_status = 'ACTIVE'
            ORDER BY bs.service_id
            """;

    private static final String FIND_ACTIVE_SERVICE = """
            SELECT b.biller_id, bs.service_id, bs.is_active
            FROM billers b
            JOIN biller_services bs ON bs.biller_id = b.biller_id
            WHERE b.biller_code = ?
              AND b.biller_status = 'ACTIVE'
              AND bs.service_code = ?
            ORDER BY bs.service_id
            """;

    private final JdbcTemplate jdbcTemplate;

    public BillerServiceLookup(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<BillerServiceReference> findActiveServices(String billerCode) {
        return queryActiveServices(FIND_ACTIVE_SERVICES, billerCode);
    }

    public List<BillerServiceReference> findActiveServices(String billerCode, String serviceCode) {
        return queryActiveServices(FIND_ACTIVE_SERVICE, billerCode, serviceCode);
    }

    private List<BillerServiceReference> queryActiveServices(String query, Object... parameters) {
        return jdbcTemplate.query(
                query,
                (resultSet, rowNumber) -> new BillerServiceReference(
                        resultSet.getLong("biller_id"),
                        resultSet.getLong("service_id"),
                        resultSet.getBoolean("is_active")),
                parameters).stream()
                .filter(BillerServiceReference::active)
                .toList();
    }
}
