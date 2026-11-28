package com.premisave.wallet.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

/**
 * A crypto address a person keeps on their wallet for withdrawals through NOWPayments, so they pick it from a list
 * instead of pasting a long address each time. It belongs to the user, not to a wallet balance, and it is never used
 * to move money by itself: a withdrawal still needs its own request and its own email verification code.
 */
@Data
@Document(collection = "saved_crypto_addresses")
public class SavedCryptoAddress {

    @Id
    private String id;

    private String userId;

    /** What the person calls it, for example "My Ledger". */
    private String label;

    /** The NOWPayments currency code in lower case, for example btc, eth or usdttrc20. */
    private String currency;

    private String address;

    /** The tag or memo some coins need next to the address (XRP, TON and similar). */
    private String memo;

    private LocalDateTime createdAt;
}
