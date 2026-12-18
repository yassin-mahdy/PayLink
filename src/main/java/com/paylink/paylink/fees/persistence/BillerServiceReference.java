package com.paylink.paylink.fees.persistence;

public record BillerServiceReference(Long billerId, Long serviceId, boolean active) {
}
