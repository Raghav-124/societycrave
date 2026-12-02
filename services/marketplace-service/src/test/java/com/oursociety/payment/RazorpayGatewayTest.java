package com.oursociety.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.test.web.client.MockRestServiceServer;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;

class RazorpayGatewayTest {
    @Test
    void acceptsOnlyTheExpectedPaymentSignature() throws Exception {
        RazorpayGateway gateway = new RazorpayGateway(
            RestClient.builder(), new ObjectMapper(), true, true, "https://api.razorpay.com",
            "rzp_test_key", "test-secret", "webhook-secret");
        String payload = UUID.randomUUID() + "|pay_test_123";
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));

        assertThat(gateway.verifyPaymentSignature(payload.split("\\|", 2)[0], "pay_test_123", signature)).isTrue();
        assertThat(gateway.verifyPaymentSignature(payload.split("\\|", 2)[0], "pay_test_123", signature + "00")).isFalse();
    }

    @Test
    void verifiesWebhookSignatureAgainstTheExactRawBody() throws Exception {
        RazorpayGateway gateway = new RazorpayGateway(
            RestClient.builder(), new ObjectMapper(), true, true, "https://api.razorpay.com",
            "rzp_test_key", "test-secret", "webhook-secret");
        byte[] rawBody = " { \"event\":\"payment.captured\",\"payload\":{\"note\":\"café\"} } \n"
            .getBytes(StandardCharsets.UTF_8);
        String signature = hmac(rawBody, "webhook-secret");
        assertThat(gateway.verifyWebhookSignature(rawBody, signature)).isTrue();
        assertThat(gateway.verifyWebhookSignature(new String(rawBody, StandardCharsets.UTF_8).trim()
            .getBytes(StandardCharsets.UTF_8), signature)).isFalse();
    }

    private static String hmac(byte[] payload, String secret) throws Exception {
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(payload));
    }

    @Test
    void fetchesAuthoritativePaymentDetailsFromRazorpay() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.razorpay.com/v1/payments/pay_test_123"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess("""
                {"id":"pay_test_123","order_id":"order_test_123","amount":1500,
                 "currency":"INR","status":"captured"}
                """, MediaType.APPLICATION_JSON));
        RazorpayGateway gateway = new RazorpayGateway(
            builder, new ObjectMapper(), true, true, "https://api.razorpay.com",
            "rzp_test_key", "test-secret", "webhook-secret");

        assertThat(gateway.fetchPayment("pay_test_123"))
            .isEqualTo(new PaymentGateway.ProviderPayment("pay_test_123", "order_test_123", 1500, "INR", "captured"));
        server.verify();
    }

    @Test
    void findsCapturedPaymentForAnOrderDuringExpiryReconciliation() {
        RestClient.Builder builder=RestClient.builder();
        MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.razorpay.com/v1/orders/order_test_123/payments"))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withSuccess("""
                {"items":[
                  {"id":"pay_failed","order_id":"order_test_123","amount":1500,"currency":"INR","status":"failed"},
                  {"id":"pay_captured","order_id":"order_test_123","amount":1500,"currency":"INR","status":"captured"}
                ]}
                """,MediaType.APPLICATION_JSON));
        RazorpayGateway gateway=new RazorpayGateway(builder,new ObjectMapper(),true,true,
            "https://api.razorpay.com","rzp_test_key","test-secret","webhook-secret");

        assertThat(gateway.fetchPaymentsForOrder("order_test_123"))
            .containsExactly(
                new PaymentGateway.ProviderPayment("pay_failed","order_test_123",1500,"INR","failed"),
                new PaymentGateway.ProviderPayment("pay_captured","order_test_123",1500,"INR","captured"));
        server.verify();
    }

    @Test
    void submitsRefundWithStableIdempotencyKeyAndChecksProviderResponse() {
        RestClient.Builder builder=RestClient.builder();
        MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.razorpay.com/v1/payments/pay_test_123/refund"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("X-Refund-Idempotency","sc-refund-test-order-123"))
            .andExpect(content().json("{\"amount\":500,\"receipt\":\"sc-refund-test-order-123\"}"))
            .andRespond(withSuccess("""
                {"id":"rfnd_test_123","payment_id":"pay_test_123","amount":500,"currency":"INR","status":"pending"}
                """,MediaType.APPLICATION_JSON));
        RazorpayGateway gateway=new RazorpayGateway(builder,new ObjectMapper(),true,true,"https://api.razorpay.com",
            "rzp_test_key","test-secret","webhook-secret");
        assertThat(gateway.requestRefund("pay_test_123",500,"sc-refund-test-order-123"))
            .isEqualTo(new PaymentGateway.RefundResponse("rfnd_test_123",500,"INR","pending"));
        server.verify();
    }

    @Test
    void refusesProviderCallsWhenNotExplicitlyInTestMode() {
        RazorpayGateway gateway=new RazorpayGateway(RestClient.builder(),new ObjectMapper(),true,false,
            "https://api.razorpay.com","rzp_live_unusable","secret","webhook");
        org.assertj.core.api.Assertions.assertThatThrownBy(()->gateway.requestRefund("pay_x",100,"stable-refund-key"))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }

    @Test
    void refusesLiveKeyEvenWhenTestModeFlagIsEnabled() {
        RazorpayGateway gateway=new RazorpayGateway(RestClient.builder(),new ObjectMapper(),true,true,
            "https://api.razorpay.com","rzp_live_unusable","secret","webhook");
        org.assertj.core.api.Assertions.assertThatThrownBy(()->gateway.requestRefund("pay_x",100,"stable-refund-key"))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
}
