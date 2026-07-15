package com.smartpay.payment;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class RazorpayService {

    @Value("${razorpay.key.id}")
    private String keyId;

    @Value("${razorpay.key.secret}")
    private String keySecret;

    public String createOrder(Integer amount, String currency, String receipt) throws RazorpayException {
        if (keySecret == null || keySecret.isBlank() || keySecret.startsWith("demo_")) {
            JSONObject mock = new JSONObject();
            mock.put("id", "order_demo_" + System.currentTimeMillis());
            mock.put("amount", amount);
            mock.put("currency", currency == null || currency.isBlank() ? "INR" : currency);
            mock.put("receipt", receipt == null || receipt.isBlank() ? "rcpt_" + System.currentTimeMillis() : receipt);
            mock.put("status", "created");
            return mock.toString();
        }
        RazorpayClient client = new RazorpayClient(keyId, keySecret);

        JSONObject options = new JSONObject();
        options.put("amount", amount);
        options.put("currency", currency == null || currency.isBlank() ? "INR" : currency);
        options.put("receipt", receipt == null || receipt.isBlank() ? "rcpt_" + System.currentTimeMillis() : receipt);
        options.put("payment_capture", 1);

        Order order = client.orders.create(options);
        return order.toJson().toString();
    }

    public boolean verifyPaymentSignature(String orderId, String paymentId, String signature) throws RazorpayException {
        if (keySecret == null || keySecret.isBlank() || keySecret.startsWith("demo_")) {
            return signature != null && !signature.isBlank();
        }
        String payload = orderId + "|" + paymentId;
        return Utils.verifySignature(payload, signature, keySecret);
    }
}
