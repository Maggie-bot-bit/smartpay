package com.smartpay.payment;

import com.smartpay.dto.CreateOrderRequest;
import com.smartpay.dto.VerifyPaymentRequest;
import com.smartpay.auth.AppUser;
import com.smartpay.security.CurrentUser;
import jakarta.validation.Valid;
import org.json.JSONObject;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final RazorpayService razorpayService;
    private final TransferService transferService;

    public PaymentController(RazorpayService razorpayService, TransferService transferService) {
        this.razorpayService = razorpayService;
        this.transferService = transferService;
    }

    @PostMapping("/create-order")
    public ResponseEntity<?> createOrder(@RequestBody CreateOrderRequest request) throws Exception {
        if (request.getAmount() == null || request.getAmount() <= 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Amount must be greater than 0"));
        }

        String orderJson = razorpayService.createOrder(
                request.getAmount(),
                request.getCurrency(),
                request.getReceipt()
        );

        JSONObject order = new JSONObject(orderJson);

        Map<String, Object> response = new HashMap<>();
        response.put("id", order.get("id"));
        response.put("amount", order.get("amount"));
        response.put("currency", order.get("currency"));
        response.put("receipt", order.optString("receipt"));
        response.put("status", order.optString("status"));
        response.put("raw", order.toMap());

        return ResponseEntity.ok(response);
    }

    @PostMapping("/verify")
    public ResponseEntity<?> verifyPayment(@RequestBody VerifyPaymentRequest request) throws Exception {
        boolean valid = razorpayService.verifyPaymentSignature(
                request.getRazorpayOrderId(),
                request.getRazorpayPaymentId(),
                request.getRazorpaySignature()
        );

        if (valid) {
            return ResponseEntity.ok(Map.of(
                    "status", "success",
                    "message", "Payment verified successfully"
            ));
        }

        return ResponseEntity.badRequest().body(Map.of(
                "status", "failed",
                "message", "Invalid payment signature"
        ));
    }

    @PostMapping("/transfer")
    public Map<String, Object> transfer(@CurrentUser AppUser user,
                                        @Valid @RequestBody PaymentDtos.TransferRequest request) {
        return transferService.transfer(user, request);
    }

    @GetMapping("/transfers")
    public Map<String, Object> transfers(@CurrentUser AppUser user,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String category,
                                         @RequestParam(required = false) String query,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return transferService.list(user, status, category, query, page, size);
    }

    @GetMapping("/transfers/pending")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> pendingTransfers() {
        return transferService.pending();
    }

    @PostMapping("/transfers/{transferId}/review")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> review(@PathVariable Long transferId,
                                      @Valid @RequestBody PaymentDtos.ReviewRequest request) {
        return transferService.review(transferId, request.approve(), request.note());
    }

    @PostMapping("/transfers/{transferId}/reverse")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> reverse(@PathVariable Long transferId,
                                       @Valid @RequestBody PaymentDtos.ReverseRequest request) {
        return transferService.reverse(transferId, request.reason());
    }
}
