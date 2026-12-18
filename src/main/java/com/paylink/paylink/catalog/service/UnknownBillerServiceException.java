package com.paylink.paylink.catalog.service;

public class UnknownBillerServiceException extends RuntimeException {

    public UnknownBillerServiceException(String billerCode, String serviceCode) {
        super("Unknown biller service: " + billerCode + "/" + serviceCode);
    }
}
