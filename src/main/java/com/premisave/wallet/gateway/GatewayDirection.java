package com.premisave.wallet.gateway;

/** Which way money moves through a gateway. */
public enum GatewayDirection {
    DEPOSIT("Deposits"),
    WITHDRAWAL("Withdrawals");

    private final String label;

    GatewayDirection(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
