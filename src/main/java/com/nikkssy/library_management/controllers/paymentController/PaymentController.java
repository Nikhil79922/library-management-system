package com.nikkssy.library_management.controllers.paymentController;

import com.nikkssy.library_management.dto.commonRes.SuccessResponse;
import com.nikkssy.library_management.dto.payment.request.CreatePaymentRequest;
import com.nikkssy.library_management.dto.payment.request.PaymentVerifyRequest;
import com.nikkssy.library_management.dto.payment.response.PaymentOrderResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentResponse;
import com.nikkssy.library_management.dto.payment.response.PaymentVerificationResult;
import com.nikkssy.library_management.services.impl.PaymentService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@Tag(
        name = "Payments",
        description = "Payment creation, verification and webhook APIs"
)
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/create/{subscriptionId}")
    @Operation(
            summary = "Create payment order",
            description = "Creates a payment order for the selected subscription."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Payment order created successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid payment request"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "404", description = "Subscription not found")
    })
    public ResponseEntity<SuccessResponse<PaymentOrderResponse>> createPaymentOrder(
            @PathVariable Long subscriptionId,
            @Valid @RequestBody CreatePaymentRequest request
    ) {

        PaymentOrderResponse response =
                paymentService.createPaymentOrder(request, subscriptionId);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                new SuccessResponse<>(
                        true,
                        "Payment order created successfully",
                        response,
                        LocalDateTime.now(),
                        HttpStatus.CREATED.value()
                )
        );
    }

    @PostMapping("/verify")
    @Operation(
            summary = "Verify payment",
            description = "Verifies the payment details received from the payment gateway."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment verified successfully"),
            @ApiResponse(responseCode = "400", description = "Payment verification failed"),
            @ApiResponse(responseCode = "404", description = "Payment not found")
    })
    public ResponseEntity<SuccessResponse<PaymentVerificationResult>> paymentVerify(
            @Valid @RequestBody PaymentVerifyRequest request
    ) {

        PaymentVerificationResult response = paymentService.paymentVerify(request);

        return ResponseEntity.ok(
                new SuccessResponse<>(
                        true,
                        "Payment verified successfully",
                        response,
                        LocalDateTime.now(),
                        HttpStatus.OK.value()
                )
        );
    }

    @PostMapping("/webhook/razorpay")
    @Operation(
            summary = "Handle Razorpay webhook",
            description = "Processes Razorpay payment events after verifying the webhook signature."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Razorpay webhook processed successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid webhook signature or payload")
    })
    public ResponseEntity<Void> handleRazorpayWebhook(
            @RequestBody byte[] payload,
            @RequestHeader("X-Razorpay-Signature") String signature
    ) {

        paymentService.handleRazorpayWebhook(payload, signature);

        return ResponseEntity.ok().build();
    }

    @PostMapping("/webhook/stripe")
    @Operation(
            summary = "Handle Stripe webhook",
            description = "Processes Stripe payment events after verifying the webhook signature."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stripe webhook processed successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid webhook signature or payload")
    })
    public ResponseEntity<Void> handleStripeWebhook(
            @RequestBody byte[] payload,
            @RequestHeader("Stripe-Signature") String signature
    ) {

        paymentService.handleStripeWebhook(payload, signature);

        return ResponseEntity.ok().build();
    }
}
