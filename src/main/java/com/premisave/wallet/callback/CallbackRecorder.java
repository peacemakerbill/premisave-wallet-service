package com.premisave.wallet.callback;

import com.premisave.wallet.entity.CallbackEvent;
import com.premisave.wallet.repository.CallbackEventRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Keeps what the payment providers send to this service, so a person can read it in the app. Saving never breaks the
 * callback itself: if the database cannot take the record, the failure is logged and the callback carries on.
 */
@Slf4j
@Service
public class CallbackRecorder {

    /** Request attributes a controller can set to say what it did, so the saved event says more than the HTTP status. */
    public static final String OUTCOME = "premisave.callback.outcome";
    public static final String NOTE = "premisave.callback.note";

    private static final int MAX_PAYLOAD = 16_000;
    private static final int MAX_RESPONSE = 2_000;
    private static final int MAX_VALUE = 240;

    /** A place in the payload worth showing in the summary. */
    private static final Set<String> WANTED = Set.of(
            "TransID", "TransAmount", "BillRefNumber", "MSISDN", "FirstName", "LastName", "BusinessShortCode",
            "ResultCode", "ResultDesc", "ConversationID", "OriginatorConversationID", "TransactionID",
            "CheckoutRequestID", "MerchantRequestID", "ResponseCode", "ResponseDescription",
            "type", "id", "event", "event_type", "status", "payment_status");

    public record Kind(String provider, String kind) {}

    private static final Map<String, Kind> KINDS = Map.ofEntries(
            Map.entry("/payments/stk-callback", new Kind("MPESA", "STK_CALLBACK")),
            Map.entry("/payments/c2b-validation", new Kind("MPESA", "C2B_VALIDATION")),
            Map.entry("/payments/c2b-confirmation", new Kind("MPESA", "C2B_CONFIRMATION")),
            Map.entry("/payments/mpesa/b2c/result", new Kind("MPESA", "B2C_RESULT")),
            Map.entry("/payments/mpesa/b2c/timeout", new Kind("MPESA", "B2C_TIMEOUT")),
            Map.entry("/payments/mpesa/b2b/result", new Kind("MPESA", "B2B_RESULT")),
            Map.entry("/payments/mpesa/b2b/timeout", new Kind("MPESA", "B2B_TIMEOUT")),
            Map.entry("/payments/mpesa/balance/result", new Kind("MPESA", "BALANCE_RESULT")),
            Map.entry("/payments/mpesa/balance/timeout", new Kind("MPESA", "BALANCE_TIMEOUT")),
            Map.entry("/payments/mpesa/transactionstatus/result", new Kind("MPESA", "STATUS_RESULT")),
            Map.entry("/payments/mpesa/transactionstatus/timeout", new Kind("MPESA", "STATUS_TIMEOUT")),
            Map.entry("/payments/mpesa/reversal/result", new Kind("MPESA", "REVERSAL_RESULT")),
            Map.entry("/payments/mpesa/reversal/timeout", new Kind("MPESA", "REVERSAL_TIMEOUT")),
            Map.entry("/payments/mpesa/b2pochi/result", new Kind("MPESA", "POCHI_RESULT")),
            Map.entry("/payments/mpesa/b2pochi/timeout", new Kind("MPESA", "POCHI_TIMEOUT")),
            Map.entry("/payments/mpesa/pull/callback", new Kind("MPESA", "PULL_CALLBACK")),
            Map.entry("/payments/stripe/webhook", new Kind("STRIPE", "WEBHOOK")),
            Map.entry("/payments/stripe/connect/webhook", new Kind("STRIPE", "CONNECT_WEBHOOK")),
            Map.entry("/payments/paypal/webhook", new Kind("PAYPAL", "WEBHOOK")),
            Map.entry("/payments/flutterwave/webhook", new Kind("FLUTTERWAVE", "WEBHOOK")),
            Map.entry("/payments/nowpayments/webhook", new Kind("NOWPAYMENTS", "WEBHOOK")));

    private final CallbackEventRepository events;
    private final JsonMapper json = JsonMapper.builder().build();

    public CallbackRecorder(CallbackEventRepository events) {
        this.events = events;
    }

    /** Which callback a path is, or empty when the path is not one a provider calls. */
    public static Optional<Kind> classify(String path) {
        if (path == null) return Optional.empty();
        String p = path.length() > 1 && path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        Kind k = KINDS.get(p);
        if (k != null) return Optional.of(k);
        if (p.startsWith("/payments/commercial/rail/")) return Optional.of(new Kind("COMMERCIAL", "RAIL_CALLBACK"));
        return Optional.empty();
    }

    /** Saves one event. Never throws. */
    public void record(String path, String source, Kind kind, Integer status, String outcome, String note,
                       String payload, String response, String remote, long millis) {
        try {
            CallbackEvent e = new CallbackEvent();
            e.setProvider(kind.provider());
            e.setKind(kind.kind());
            e.setSource(source);
            e.setPath(path);
            e.setHttpStatus(status);
            e.setPayload(cut(payload, MAX_PAYLOAD));
            e.setResponse(cut(response, MAX_RESPONSE));
            Map<String, Object> summary = summarise(payload);
            e.setSummary(summary);
            e.setOutcome(outcome != null && !outcome.isBlank() ? outcome : derive(kind.kind(), status, summary));
            e.setNote(note == null || note.isBlank() ? null : note);
            e.setRemoteAddress(remote);
            e.setDurationMs(millis);
            e.setCreatedAt(LocalDateTime.now());
            events.save(e);
        } catch (RuntimeException ex) {
            log.warn("Could not save the {} callback {}: {}", kind.provider(), kind.kind(), ex.getMessage());
        }
    }

    private static String derive(String kind, Integer status, Map<String, Object> summary) {
        if (status != null && status >= 400) return "ERROR";
        if (kind.endsWith("_TIMEOUT")) return "TIMEOUT";
        Object code = summary.get("ResultCode");
        if (code != null) return "0".equals(String.valueOf(code)) ? "SUCCESS" : "FAILED";
        return "RECEIVED";
    }

    /** The ids, account, amount and result in the body, wherever they sit in it. */
    Map<String, Object> summarise(String payload) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (payload == null || payload.isBlank()) return out;
        try {
            collect(json.readValue(payload, Object.class), out, 0);
        } catch (RuntimeException e) {
            // Not JSON, or not the shape expected. The raw body is still saved.
        }
        return out;
    }

    private static void collect(Object node, Map<String, Object> out, int depth) {
        if (depth > 7) return;
        if (node instanceof Map<?, ?> m) {
            // Daraja lists results as Key and Value pairs, and an STK callback lists Name and Value pairs.
            Object name = m.containsKey("Key") ? m.get("Key") : m.get("Name");
            if (name != null && m.containsKey("Value") && isScalar(m.get("Value"))) {
                out.putIfAbsent(String.valueOf(name), shorten(m.get("Value")));
                return;
            }
            for (Map.Entry<?, ?> e : m.entrySet()) {
                String key = String.valueOf(e.getKey());
                Object value = e.getValue();
                if (isScalar(value)) {
                    if (WANTED.contains(key)) out.putIfAbsent(key, shorten(value));
                } else {
                    collect(value, out, depth + 1);
                }
            }
        } else if (node instanceof List<?> list) {
            for (Object item : list) collect(item, out, depth + 1);
        }
    }

    private static boolean isScalar(Object v) {
        return v instanceof String || v instanceof Number || v instanceof Boolean;
    }

    private static Object shorten(Object v) {
        if (v instanceof String s && s.length() > MAX_VALUE) return s.substring(0, MAX_VALUE) + "...";
        return v;
    }

    private static String cut(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
