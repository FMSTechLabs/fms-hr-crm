package com.fms.hr_crm.platform.billing;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The payment gateways there are; customers pay through the current one (manual UPI for now). */
@Component
public class PaymentGateways {

    private final Map<String, PaymentGateway> byId;

    public PaymentGateways(List<PaymentGateway> gateways) {
        this.byId = gateways.stream().collect(Collectors.toMap(PaymentGateway::id, Function.identity()));
    }

    public PaymentGateway current() {
        return get(ManualUpiPaymentGateway.ID);
    }

    public PaymentGateway get(String id) {
        var gateway = byId.get(id);
        if (gateway == null) {
            throw new IllegalStateException("No payment gateway " + id);
        }
        return gateway;
    }
}
