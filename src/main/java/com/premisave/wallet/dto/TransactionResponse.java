package com.premisave.wallet.dto;

import com.premisave.wallet.enums.TransactionStatus;
import com.premisave.wallet.enums.TransactionType;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class TransactionResponse {
    private String id;
    private TransactionType type;
    private TransactionStatus status;
    private BigDecimal amount;
    private String currency;
    private String description;
    private LocalDateTime createdAt;

    /** Whose transaction it is. Filled for administrators, who need to see the person behind a line. Null in a person's own history. */
    private String userId;
    private String walletId;

    /** Our own idempotency key and the provider's code (an M-Pesa receipt, a PayPal order). Filled for administrators. */
    private String reference;
    private String providerReference;

    /** What a person's own history needs: the first seven fields. */
    public TransactionResponse(String id, TransactionType type, TransactionStatus status, BigDecimal amount,
                               String currency, String description, LocalDateTime createdAt) {
        this(id, type, status, amount, currency, description, createdAt, null, null, null, null);
    }
}