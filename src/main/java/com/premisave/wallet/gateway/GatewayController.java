package com.premisave.wallet.gateway;

import com.premisave.wallet.dto.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The payment gateway switches. Customers read the state at {@code GET /wallet/gateways}. Staff use {@code /admin/gateways}:
 * administrators and finance can switch gateways, operations can only look. SecurityConfig already limits /admin to staff.
 */
@RestController
public class GatewayController {

    /** What staff send to save a gateway. reopenAt is an ISO 8601 time such as 2026-12-04T09:30:00Z. */
    public record GatewayRequest(Boolean depositsOpen, Boolean withdrawalsOpen, String reasonKind, String message, String reopenAt,
                                 String notifyCustomers, Boolean notifyOnReopen, Boolean alertStaff, Boolean sendNotice) { }

    private final GatewayService gateways;

    public GatewayController(GatewayService gateways) {
        this.gateways = gateways;
    }

    @GetMapping("/wallet/gateways")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> status() {
        return ResponseEntity.ok(ApiResponse.success("Payment methods retrieved", gateways.publicView()));
    }

    @GetMapping("/admin/gateways")
    public ResponseEntity<ApiResponse<Map<String, Object>>> list(Authentication auth) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("gateways", gateways.adminView());
        data.put("canChange", canChange(auth));
        data.put("recentDays", gateways.recentDays());
        data.put("staffAddressesConfigured", gateways.staffAddressesConfigured());
        data.put("maxMessageLength", GatewayService.MAX_MESSAGE);
        return ResponseEntity.ok(ApiResponse.success("Payment gateways retrieved", data));
    }

    @PutMapping("/admin/gateways/{code}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> save(@PathVariable String code, @RequestBody GatewayRequest body, Authentication auth) {
        if (!canChange(auth)) {
            return denied();
        }
        Gateway gateway = Gateway.forCode(code).orElse(null);
        if (gateway == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error("There is no payment gateway called " + code + "."));
        }
        try {
            Instant reopenAt = body.reopenAt() == null || body.reopenAt().isBlank() ? null : Instant.parse(body.reopenAt().trim());
            GatewayService.Change change = new GatewayService.Change(body.depositsOpen(), body.withdrawalsOpen(), body.reasonKind(),
                    body.message(), reopenAt, body.notifyCustomers(), body.notifyOnReopen(), body.alertStaff(), body.sendNotice());
            return ResponseEntity.ok(ApiResponse.success(gateway.label() + " saved", gateways.update(gateway, change, auth.getName())));
        } catch (DateTimeParseException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("The time to switch it back on is not a valid date and time."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @PostMapping("/admin/gateways/{code}/notify")
    public ResponseEntity<ApiResponse<Map<String, Object>>> notifyAgain(@PathVariable String code, Authentication auth) {
        if (!canChange(auth)) {
            return denied();
        }
        Gateway gateway = Gateway.forCode(code).orElse(null);
        if (gateway == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error("There is no payment gateway called " + code + "."));
        }
        try {
            return ResponseEntity.ok(ApiResponse.success("Notice sent", gateways.resendNotice(gateway, auth.getName())));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @GetMapping("/admin/gateways/{code}/audience")
    public ResponseEntity<ApiResponse<Map<String, Object>>> audience(@PathVariable String code, @RequestParam String scope) {
        Gateway gateway = Gateway.forCode(code).orElse(null);
        if (gateway == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error("There is no payment gateway called " + code + "."));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scope", scope);
        data.put("count", gateways.audienceSize(gateway, scope.trim().toUpperCase()));
        data.put("recentDays", gateways.recentDays());
        return ResponseEntity.ok(ApiResponse.success("People counted", data));
    }

    @GetMapping("/admin/gateways/events")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> events(@RequestParam(required = false) String gateway,
                                                                         @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(ApiResponse.success("History retrieved", gateways.history(gateway, limit)));
    }

    private static boolean canChange(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        for (GrantedAuthority a : auth.getAuthorities()) {
            String name = a.getAuthority();
            if ("ROLE_ADMIN".equals(name) || "ADMIN".equals(name) || "ROLE_FINANCE".equals(name) || "FINANCE".equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static <T> ResponseEntity<ApiResponse<T>> denied() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponse.error("Only an administrator or finance can switch a payment gateway."));
    }
}
