package com.nikkssy.library_management.dto.payment.response;


public record PaymentLinkResponse(
         String payment_link_url,
         String payment_link_id
) {
}
