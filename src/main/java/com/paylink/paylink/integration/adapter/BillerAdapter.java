package com.paylink.paylink.integration.adapter;

import com.paylink.paylink.integration.api.BillerGateway;

/** Talks to one biller. The factory picks the right adapter by its code. */
public interface BillerAdapter extends BillerGateway {

    String billerCode();
}
