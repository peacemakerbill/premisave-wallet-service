package com.premisave.wallet.controller;

import com.premisave.wallet.dto.ApiResponse;
import com.premisave.wallet.entity.CallbackEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The callbacks and webhooks that payment providers sent to this service, and what it did about each one, so staff read
 * them in the app and do not search the log. Open to ADMIN, FINANCE and OPERATIONS (the /admin rule in SecurityConfig).
 */
@RestController
@RequestMapping("/admin/wallet/callbacks")
@RequiredArgsConstructor
public class AdminCallbackController {

    private final MongoTemplate mongo;
    private final JsonMapper json = JsonMapper.builder().build();

    /**
     * Newest first. All filters are optional: provider (MPESA, STRIPE...), kind (C2B_CONFIRMATION...), outcome, source
     * (PROVIDER or SIMULATED), q (a word in the summary, such as a receipt number or phone number) and since (an instant,
     * for example 2026-11-28T10:15:00Z, so a screen can ask only for what arrived after it started).
     */
    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> list(
            @RequestParam(required = false) String provider,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String outcome,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String since,
            @RequestParam(required = false) Integer size) {
        List<Criteria> all = new ArrayList<>();
        if (has(provider)) all.add(Criteria.where("provider").is(provider.trim().toUpperCase()));
        if (has(kind)) all.add(Criteria.where("kind").regex("^" + Pattern.quote(kind.trim().toUpperCase())));
        if (has(outcome)) all.add(Criteria.where("outcome").is(outcome.trim().toUpperCase()));
        if (has(source)) all.add(Criteria.where("source").is(source.trim().toUpperCase()));
        if (has(since)) {
            LocalDateTime from = parse(since.trim());
            if (from == null) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(ApiResponse.error("since must be a date and time such as 2026-11-28T10:15:00Z"));
            }
            all.add(Criteria.where("createdAt").gte(from));
        }
        if (has(q)) {
            String word = Pattern.quote(q.trim());
            all.add(new Criteria().orOperator(
                    Criteria.where("payload").regex(word, "i"),
                    Criteria.where("note").regex(word, "i")));
        }
        Query query = new Query().with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .limit(Math.max(1, Math.min(size == null ? 50 : size, 200)));
        if (!all.isEmpty()) query.addCriteria(new Criteria().andOperator(all.toArray(new Criteria[0])));
        // The list leaves the bodies out. They can be long, and the detail call has them.
        query.fields().exclude("payload", "response");

        List<Map<String, Object>> content = new ArrayList<>();
        for (CallbackEvent e : mongo.find(query, CallbackEvent.class)) content.add(view(e, false));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("content", content);
        return ResponseEntity.ok(ApiResponse.success("Callbacks retrieved", data));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> get(@PathVariable String id) {
        CallbackEvent e = mongo.findById(id, CallbackEvent.class);
        if (e == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error("That callback is no longer kept"));
        }
        return ResponseEntity.ok(ApiResponse.success("Callback retrieved", view(e, true)));
    }

    private Map<String, Object> view(CallbackEvent e, boolean full) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("provider", e.getProvider());
        m.put("kind", e.getKind());
        m.put("source", e.getSource());
        m.put("outcome", e.getOutcome());
        m.put("status", e.getOutcome());
        m.put("note", e.getNote());
        m.put("httpStatus", e.getHttpStatus());
        m.put("path", e.getPath());
        m.put("summary", e.getSummary());
        m.put("remoteAddress", e.getRemoteAddress());
        m.put("durationMs", e.getDurationMs());
        m.put("createdAt", e.getCreatedAt() == null ? null : e.getCreatedAt().atZone(ZoneId.systemDefault()).toInstant().toString());
        if (full) {
            m.put("payload", parsed(e.getPayload()));
            m.put("response", parsed(e.getResponse()));
        }
        return m;
    }

    /** The body as JSON when it is JSON, so the app can lay it out, and as text when it is not. */
    private Object parsed(String body) {
        if (body == null || body.isBlank()) return null;
        try {
            return json.readValue(body, Object.class);
        } catch (RuntimeException ex) {
            return body;
        }
    }

    private static boolean has(String s) {
        return s != null && !s.isBlank();
    }

    private static LocalDateTime parse(String text) {
        try {
            return LocalDateTime.ofInstant(Instant.parse(text), ZoneId.systemDefault());
        } catch (DateTimeParseException ignored) {
            // Not an instant. Try a local date and time.
        }
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }
}
