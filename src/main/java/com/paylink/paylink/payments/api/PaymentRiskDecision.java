package com.paylink.paylink.payments.api;

public record PaymentRiskDecision(
        boolean approved,
        boolean policyConfigured,
        String reasonCode,
        String reason) {

    public PaymentRiskDecision {
        if (approved && !policyConfigured) {
            throw new IllegalArgumentException("An unavailable fraud policy cannot approve a payment");
        }
        if (!approved && (reason == null || reason.isBlank()
                || (policyConfigured && (reasonCode == null || reasonCode.isBlank())))) {
            throw new IllegalArgumentException("A fraud rejection requires a clear reason");
        }
    }

    public static PaymentRiskDecision pass() {
        return new PaymentRiskDecision(true, true, null, null);
    }

    public static PaymentRiskDecision rejected(String reasonCode, String reason) {
        return new PaymentRiskDecision(false, true, reasonCode, reason);
    }

    public static PaymentRiskDecision policyUnavailable(String reason) {
        return new PaymentRiskDecision(false, false, "FRAUD_POLICY_UNCONFIGURED", reason);
    }
}
