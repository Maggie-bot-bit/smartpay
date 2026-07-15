package com.smartpay.paymentlink;

import com.smartpay.auth.AppUser;
import com.smartpay.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.view.RedirectView;

import java.util.List;
import java.util.Map;

@RestController
@CrossOrigin(origins = "*")
public class PaymentLinkController {
    private final PaymentLinkService paymentLinkService;

    public PaymentLinkController(PaymentLinkService paymentLinkService) {
        this.paymentLinkService = paymentLinkService;
    }

    @PostMapping("/api/payment-links")
    public Map<String, Object> create(@CurrentUser AppUser user,
                                      @Valid @RequestBody PaymentLinkDtos.CreatePaymentLinkRequest request) {
        return paymentLinkService.create(user, request);
    }

    @GetMapping("/api/payment-links")
    public List<Map<String, Object>> list(@CurrentUser AppUser user) {
        return paymentLinkService.list(user);
    }

    @GetMapping("/api/payment-links/public/{code}")
    public Map<String, Object> publicView(@PathVariable String code) {
        return paymentLinkService.publicView(code);
    }

    @PostMapping("/api/payment-links/{code}/pay")
    public Map<String, Object> pay(@CurrentUser AppUser user, @PathVariable String code,
                                   @Valid @RequestBody PaymentLinkDtos.PayPaymentLinkRequest request) {
        return paymentLinkService.pay(user, code, request);
    }

    @GetMapping("/p/{code}")
    public Object shortLink(@PathVariable String code, @RequestParam(defaultValue = "json") String format) {
        if ("redirect".equals(format)) {
            return new RedirectView("/api/payment-links/public/" + code);
        }
        return ResponseEntity.ok(paymentLinkService.publicView(code));
    }
}
