package com.premisave.wallet.controller;

import com.premisave.wallet.dto.ApiResponse;
import com.premisave.wallet.dto.ActivityResponse;
import com.premisave.wallet.service.TransactionService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService transactionService;

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<List<ActivityResponse>>> getHistory(Authentication auth, HttpServletRequest request) {
        // The records are kept under the user id, which the token filter puts on the request. The authentication's name is the
        // email, so reading by it found nothing and "All activity" came back empty while each kind still had rows.
        String userId = (String) request.getAttribute("userId");
        if (userId == null) userId = auth.getName();
        List<ActivityResponse> history = transactionService.getTransactionHistory(userId);
        return ResponseEntity.ok(ApiResponse.success("Transaction history retrieved", history));
    }
}