package com.premisave.wallet.settings;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The settings of this service for administrators: what each one is, the value in force, where it comes from, and
 * the calls to change it or put it back to .env. Answers with { success, message, data }.
 */
@RestController
@RequestMapping("/admin/settings")
public class AdminSettingsController {

    private final RuntimeSettingsService settings;

    public AdminSettingsController(RuntimeSettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> list(Authentication auth) {
        if (!isAdmin(auth)) {
            return denied();
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", settings.info());
        data.put("settings", settings.view());
        return reply(HttpStatus.OK, true, "Settings retrieved", data);
    }

    @PutMapping("/{key:.+}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable String key, @RequestBody Map<String, Object> body,
                                                      Authentication auth) {
        if (!isAdmin(auth)) {
            return denied();
        }
        try {
            Object value = body == null ? null : body.get("value");
            return reply(HttpStatus.OK, true, "Setting saved", settings.update(key, value == null ? null : String.valueOf(value), auth.getName()));
        } catch (IllegalArgumentException e) {
            return reply(HttpStatus.BAD_REQUEST, false, e.getMessage(), null);
        }
    }

    @DeleteMapping("/{key:.+}")
    public ResponseEntity<Map<String, Object>> reset(@PathVariable String key, Authentication auth) {
        if (!isAdmin(auth)) {
            return denied();
        }
        try {
            return reply(HttpStatus.OK, true, "Setting reset to the .env value", settings.reset(key, auth.getName()));
        } catch (IllegalArgumentException e) {
            return reply(HttpStatus.BAD_REQUEST, false, e.getMessage(), null);
        }
    }

    private static boolean isAdmin(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        for (GrantedAuthority a : auth.getAuthorities()) {
            String name = a.getAuthority();
            if ("ROLE_ADMIN".equals(name) || "ADMIN".equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static ResponseEntity<Map<String, Object>> denied() {
        return reply(HttpStatus.FORBIDDEN, false, "Only an administrator can see or change settings.", null);
    }

    private static ResponseEntity<Map<String, Object>> reply(HttpStatus status, boolean success, String message, Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", success);
        body.put("message", message);
        body.put("data", data);
        return ResponseEntity.status(status).body(body);
    }
}
