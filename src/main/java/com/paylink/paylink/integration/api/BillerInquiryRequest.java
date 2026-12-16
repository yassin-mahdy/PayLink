package com.paylink.paylink.integration.api;

import java.util.Map;

public record BillerInquiryRequest(
        String billerCode,
        String serviceCode,
        String customerAccount,
        Map<String, String> fields) {
}
