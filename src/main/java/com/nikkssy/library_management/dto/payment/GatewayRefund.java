package com.nikkssy.library_management.dto.payment;

/** A refund as its gateway sees it. failureReason is only set when it failed. */
public record GatewayRefund(String id, State state, String failureReason) {

    public enum State {
        /** Accepted, but the bank hasn't taken it yet. It can still fail. */
        ON_ITS_WAY,
        DONE,
        FAILED
    }

    public static GatewayRefund onItsWay(String id) {
        return new GatewayRefund(id, State.ON_ITS_WAY, null);
    }

    public static GatewayRefund done(String id) {
        return new GatewayRefund(id, State.DONE, null);
    }

    public static GatewayRefund failed(String id, String reason) {
        return new GatewayRefund(id, State.FAILED, reason);
    }
}
