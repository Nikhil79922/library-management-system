package com.nikkssy.library_management.dto.payment;

import java.math.BigDecimal;

/** What a gateway says about one of its payment pages. The payment details are only there when it is PAID. */
public record PaymentPage(State state, String gatewayPaymentId, BigDecimal amount, String currency) {

    public enum State {
        PAID,
        /** The member has finished, but the bank hasn't sent the money yet. */
        SETTLING,
        /** Can still be paid. */
        OPEN,
        /** Expired, cancelled, or unknown to the gateway: it can't be paid any more. */
        CLOSED
    }

    public static PaymentPage paid(String gatewayPaymentId, BigDecimal amount, String currency) {
        return new PaymentPage(State.PAID, gatewayPaymentId, amount, currency);
    }

    public static PaymentPage of(State state) {
        return new PaymentPage(state, null, null, null);
    }
}
