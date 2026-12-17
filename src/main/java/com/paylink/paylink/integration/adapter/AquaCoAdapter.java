package com.paylink.paylink.integration.adapter;

import com.paylink.paylink.integration.api.BillerInquiryRequest;
import com.paylink.paylink.integration.api.BillerInquiryResult;
import com.paylink.paylink.integration.api.BillerOutcome;
import com.paylink.paylink.integration.api.BillerPaymentRequest;
import com.paylink.paylink.integration.api.BillerPaymentResult;
import com.paylink.paylink.integration.api.BillerStatusRequest;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * Adapter for AquaCo water bills. AquaCo talks SOAP-style XML over HTTP, and answers in 2 to 4
 * seconds, so the normal 10 second timeout is enough (US-15.2).
 *
 * The XML shape and the error codes are a provisional contract, not taken from the project
 * brief (the error code list is missing, AMB-17). They must be checked against the brief.
 */
public class AquaCoAdapter implements BillerAdapter {

    public static final String BILLER_CODE = "AQUACO";
    static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);
    private static final String SOAP_PATH = "/aquaco/soap";

    /** Provisional codes and the reason shown to the customer. */
    private static final Map<String, String> REASONS = Map.of(
            "OVERPAYMENT", "The payment is higher than the bill amount.",
            "INVALID_ACCOUNT", "The water account number is not valid.");

    private final HttpClient client;
    private final String baseUrl;
    private final Duration timeout;

    public AquaCoAdapter(String baseUrl) {
        this(baseUrl, DEFAULT_TIMEOUT);
    }

    AquaCoAdapter(String baseUrl, Duration timeout) {
        this.baseUrl = baseUrl;
        this.timeout = timeout;
        this.client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout)
                .build();
    }

    @Override
    public String billerCode() {
        return BILLER_CODE;
    }

    @Override
    public BillerInquiryResult inquire(BillerInquiryRequest request) {
        String body = "<BillInquiry><accountNumber>" + xml(request.customerAccount())
                + "</accountNumber></BillInquiry>";
        Reply reply = call("BillInquiry", body);
        if (!reply.answered()) {
            return new BillerInquiryResult(BillerOutcome.UNKNOWN, null, reply.error(), "AquaCo did not answer");
        }
        String amount = valueOf(parse(reply.body()), "Amount");
        if (reply.statusCode() == 200 && amount != null) {
            try {
                return new BillerInquiryResult(BillerOutcome.SUCCESS, new BigDecimal(amount), null, null);
            } catch (NumberFormatException e) {
                // falls through to BAD_RESPONSE
            }
        }
        return new BillerInquiryResult(BillerOutcome.FAILED, null, "BAD_RESPONSE", "AquaCo returned no amount");
    }

    /** Sends the charge once. If the biller does not answer, the result is UNKNOWN and nothing is resent. */
    @Override
    public BillerPaymentResult pay(BillerPaymentRequest request) {
        String body = "<PayBill><reference>" + xml(request.paymentReference()) + "</reference>"
                + "<accountNumber>" + xml(request.customerAccount()) + "</accountNumber>"
                + "<amount>" + request.amount().toPlainString() + "</amount></PayBill>";
        return toPaymentResult(call("PayBill", body));
    }

    /** Only reads. It never sends a charge. */
    @Override
    public BillerPaymentResult checkPaymentStatus(BillerStatusRequest request) {
        String body = "<GetPaymentStatus><reference>" + xml(request.paymentReference())
                + "</reference></GetPaymentStatus>";
        return toPaymentResult(call("GetPaymentStatus", body));
    }

    private BillerPaymentResult toPaymentResult(Reply reply) {
        if (!reply.answered()) {
            return new BillerPaymentResult(BillerOutcome.UNKNOWN, null, reply.error(), "AquaCo did not answer");
        }
        Document doc = parse(reply.body());
        String status = valueOf(doc, "Status");
        if (status == null) {
            return new BillerPaymentResult(BillerOutcome.UNKNOWN, null, "BAD_RESPONSE", "AquaCo returned no status");
        }
        return switch (status) {
            case "OK" -> new BillerPaymentResult(BillerOutcome.SUCCESS, null, null, null);
            case "REJECTED" -> rejected(valueOf(doc, "ErrorCode"));
            default -> new BillerPaymentResult(BillerOutcome.UNKNOWN, null, "BAD_RESPONSE", "AquaCo returned an unknown status");
        };
    }

    private static BillerPaymentResult rejected(String code) {
        String safeCode = code == null ? "UNKNOWN_ERROR" : code;
        String reason = REASONS.getOrDefault(safeCode, "AquaCo rejected the payment (code " + safeCode + ").");
        return new BillerPaymentResult(BillerOutcome.FAILED, null, safeCode, reason);
    }

    private Reply call(String action, String bodyXml) {
        String envelope = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<soapenv:Envelope xmlns:soapenv=\"http://schemas.xmlsoap.org/soap/envelope/\">"
                + "<soapenv:Body>" + bodyXml + "</soapenv:Body></soapenv:Envelope>";
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + SOAP_PATH))
                .timeout(timeout)
                .header("Content-Type", "text/xml; charset=utf-8")
                .header("SOAPAction", action)
                .POST(HttpRequest.BodyPublishers.ofString(envelope))
                .build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            return new Reply(response.statusCode(), response.body(), null);
        } catch (HttpTimeoutException e) {
            return new Reply(0, "", "TIMEOUT");
        } catch (IOException e) {
            return new Reply(0, "", "CONNECTION_ERROR");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Reply(0, "", "INTERRUPTED");
        }
    }

    /** Returns null when the text is not valid XML. DOCTYPE is refused to block XXE attacks. */
    private static Document parse(String text) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new InputSource(new StringReader(text)));
        } catch (Exception e) {
            return null;
        }
    }

    private static String valueOf(Document doc, String name) {
        if (doc == null) {
            return null;
        }
        NodeList nodes = doc.getElementsByTagNameNS("*", name);
        return nodes.getLength() == 0 ? null : nodes.item(0).getTextContent().trim();
    }

    private static String xml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    /** What came back from AquaCo. error is set when no answer arrived at all. */
    private record Reply(int statusCode, String body, String error) {

        boolean answered() {
            return error == null;
        }
    }
}
