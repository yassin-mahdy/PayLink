package com.paylink.paylink.payments.api;

import com.paylink.paylink.payments.PaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public PaymentResponse pay(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody CreatePaymentRequest request) {
        return paymentService.pay(idempotencyKey, request);
    }

    @ExceptionHandler(PaymentException.class)
    public ResponseEntity<PaymentError> handlePaymentException(PaymentException exception) {
        HttpStatus status = switch (exception.getReason()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case UNKNOWN_BILLER, ACCOUNT_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INACTIVE_BILLER, INVALID_ACCOUNT -> HttpStatus.UNPROCESSABLE_ENTITY;
            case WALLET_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case IDEMPOTENCY_CONFLICT -> HttpStatus.CONFLICT;
            case BILLER_ADAPTER_NOT_FOUND, FRAUD_POLICY_UNCONFIGURED -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        return ResponseEntity.status(status)
                .body(new PaymentError(exception.getReason().name(), exception.getMessage()));
    }

    public record PaymentError(String code, String message) {
    }
}
