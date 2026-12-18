package com.paylink.paylink.catalog.service;

import com.paylink.paylink.catalog.entity.BillerService;
import com.paylink.paylink.catalog.entity.BillerStore;

/** Each biller has one service for now, called DEFAULT. */
public class DefaultBillerCatalogService implements BillerCatalogService {

    private final BillerStore store;

    public DefaultBillerCatalogService(BillerStore store) {
        this.store = store;
    }

    @Override
    public BillerServiceDetails getServiceDetails(String billerCode, String serviceCode) {
        if (!BillerService.DEFAULT_SERVICE_CODE.equals(serviceCode)) {
            throw new UnknownBillerServiceException(billerCode, serviceCode);
        }
        BillerService biller = store.find(billerCode)
                .orElseThrow(() -> new UnknownBillerServiceException(billerCode, serviceCode));
        return new BillerServiceDetails(
                biller.getCode(),
                serviceCode,
                biller.isActive(),
                biller.getRequiredFields(),
                biller.getMinAmount(),
                biller.getMaxAmount());
    }
}
