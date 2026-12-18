package com.paylink.paylink.fees.api;

import java.math.BigDecimal;

public interface FeeService {

    FeeResult calculateFee(String billerCode, BigDecimal billAmount, Long agentId);

    FeeResult calculateFee(String billerCode, String serviceCode, BigDecimal billAmount, Long agentId);
}
