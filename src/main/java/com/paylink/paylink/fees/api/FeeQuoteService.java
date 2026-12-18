package com.paylink.paylink.fees.api;

import java.math.BigDecimal;

/**
 * Internal payment-persistence details alongside the public fee result.
 */
public interface FeeQuoteService extends FeeService {

    FeeQuote calculateFeeQuote(String billerCode, String serviceCode, BigDecimal billAmount, Long agentId);
}
