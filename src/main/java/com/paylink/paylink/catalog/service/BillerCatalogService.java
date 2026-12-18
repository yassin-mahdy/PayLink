package com.paylink.paylink.catalog.service;

/** The catalog's public contract for other modules. They must not use its stores or tables. */
public interface BillerCatalogService {

    /**
     * Returns the details of a biller service, including a disabled one (active is false).
     *
     * @throws UnknownBillerServiceException if the biller or the service does not exist
     */
    BillerServiceDetails getServiceDetails(String billerCode, String serviceCode);
}
