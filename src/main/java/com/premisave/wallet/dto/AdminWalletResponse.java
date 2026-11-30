package com.premisave.wallet.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A wallet as an administrator sees it: the balance, every way of paying in and out that is linked to it, saved cards,
 * crypto addresses, dates and a little activity. Raw provider ids (Stripe customer, payment method and account ids, PayPal
 * vault ids) are never in here, only what a person on the finance team needs to read.
 *
 * The list of wallets fills everything that comes from the wallet itself. The single wallet call fills the rest: the
 * saved cards, the crypto addresses and the activity.
 */
@Data
@NoArgsConstructor
public class AdminWalletResponse {

    private String id;
    private String accountNumber;
    private String userId;

    /** Always kept in US dollars. */
    private BigDecimal balance;
    private String currency = "USD";

    /** The currency the person chose to deal in, and the balance in it at today's rate (null for USD or with no rate). */
    private String defaultCurrency = "USD";
    private BigDecimal defaultCurrencyBalance;

    private boolean frozen;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private String mpesaPhoneNumber;
    private String pochiPhoneNumber;

    /** The address payouts to PayPal go to, typed by the person. */
    private String paypalEmail;
    /** A PayPal account PayPal itself confirmed, kept for repeat deposits. */
    private boolean paypalConnected;
    private String paypalConnectedEmail;

    private boolean stripeCustomerLinked;
    private boolean hasSavedCard;
    private String cardBrand;
    private String cardLast4;
    private List<SavedCardView> savedCards = new ArrayList<>();

    private boolean stripeBankLinked;
    private boolean stripePayoutsEnabled;
    private String stripeBankCountry;
    private String stripeBankName;
    private String stripeBankLast4;

    private boolean flutterwaveLinked;
    private String flutterwaveNetwork;
    private String flutterwavePhone;

    private int cryptoAddressCount;
    private List<CryptoAddressView> cryptoAddresses = new ArrayList<>();

    /** How many of the ways of paying in and out are set up: M-Pesa, Pochi, PayPal, card, bank, Flutterwave, crypto. */
    private int linkedCount;

    /** Filled by the single wallet call only. */
    private Long transactionCount;
    private LocalDateTime lastActivityAt;
    private BigDecimal totalDeposited;
    private BigDecimal totalWithdrawn;

    public record SavedCardView(String brand, String last4, boolean defaultCard, LocalDateTime savedAt) {
    }

    public record CryptoAddressView(String currency, String label, String addressPreview, LocalDateTime savedAt) {
    }
}
