package com.nikkssy.library_management.entity.enums;

public enum RefundStatus {
    /** Waiting for the refund job. */
    PENDING,
    /** Being sent, or accepted by the gateway and on its way to the member. */
    PROCESSING,
    COMPLETED,
    /** The gateway refused it, or the outcome is unknown. An admin retries it, or marks it done. */
    FAILED
}
