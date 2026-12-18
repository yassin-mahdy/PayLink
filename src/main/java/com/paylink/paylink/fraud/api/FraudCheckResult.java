package com.paylink.paylink.fraud.api;

public record FraudCheckResult(boolean approved, String reasonCode, String reason) {

    public FraudCheckResult {
        if (!approved && (reasonCode == null || reasonCode.isBlank()
                || reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A fraud rejection requires a clear reason");
        }
    }

    public static FraudCheckResult pass() {
        return new FraudCheckResult(true, null, null);
    }

    public static FraudCheckResult rejected(String reasonCode, String reason) {
        return new FraudCheckResult(false, reasonCode, reason);
    }
}
