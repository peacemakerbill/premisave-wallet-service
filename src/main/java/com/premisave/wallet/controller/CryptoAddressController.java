package com.premisave.wallet.controller;

import com.premisave.wallet.dto.ApiResponse;
import com.premisave.wallet.dto.SaveCryptoAddressRequest;
import com.premisave.wallet.entity.SavedCryptoAddress;
import com.premisave.wallet.service.CryptoAddressService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The crypto addresses a person keeps for withdrawals through NOWPayments. */
@RestController
@RequestMapping("/wallet/nowpayments/addresses")
@RequiredArgsConstructor
public class CryptoAddressController {

    private final CryptoAddressService service;

    @GetMapping
    public ResponseEntity<ApiResponse<List<SavedCryptoAddress>>> list(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Saved addresses retrieved", service.list(userId(request))));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<SavedCryptoAddress>> add(@RequestBody SaveCryptoAddressRequest body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Address saved", service.add(userId(request), body)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> remove(@PathVariable String id, HttpServletRequest request) {
        service.remove(userId(request), id);
        return ResponseEntity.ok(ApiResponse.success("Address removed"));
    }

    /** The caller's real userId, stashed on the request by the JWT filter, as every wallet endpoint reads it. */
    private static String userId(HttpServletRequest request) {
        String userId = (String) request.getAttribute("userId");
        if (userId == null || userId.isBlank()) {
            throw new IllegalStateException("Authenticated request is missing a userId claim. The token may be malformed.");
        }
        return userId;
    }
}
