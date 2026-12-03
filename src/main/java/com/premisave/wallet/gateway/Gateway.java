package com.premisave.wallet.gateway;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The payment gateways customers move money through. Each one can be switched off on its own by an administrator or
 * finance, for deposits, for withdrawals or for both. The code is what the app and the database use.
 */
public enum Gateway {

    MPESA("M-Pesa", "MPESA", "MPESA_TILL"),
    PAYPAL("PayPal", "PAYPAL"),
    STRIPE("Stripe cards", "STRIPE"),
    FLUTTERWAVE("Flutterwave", "FLUTTERWAVE"),
    NOWPAYMENTS("Crypto (NOWPayments)", "NOWPAYMENTS");

    private final String label;
    private final List<String> providerNames;

    Gateway(String label, String... providerNames) {
        this.label = label;
        this.providerNames = List.of(providerNames);
    }

    public String label() {
        return label;
    }

    /** Every provider value saved on deposits and withdrawals that belongs to this gateway. */
    public List<String> providerNames() {
        return providerNames;
    }

    /** The gateway for a provider value such as MPESA_TILL or nowpayments. Empty for a provider that is not a gateway. */
    public static Optional<Gateway> forProvider(String provider) {
        if (provider == null || provider.isBlank()) {
            return Optional.empty();
        }
        String p = provider.trim().toUpperCase(Locale.ROOT);
        for (Gateway g : values()) {
            if (g.providerNames.contains(p)) {
                return Optional.of(g);
            }
        }
        return Optional.empty();
    }

    public static Optional<Gateway> forCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(code.trim().toUpperCase(Locale.ROOT).replace('-', '_')));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
