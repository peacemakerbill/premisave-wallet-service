package com.premisave.wallet.gateway;

import java.time.Instant;
import java.util.List;

/**
 * Thrown when a deposit or withdrawal asks for a gateway an administrator switched off. The handler turns it into a 503
 * the app can show as "unavailable right now", with the other gateways that still work.
 */
public class GatewayUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient Gateway gateway;
    private final transient GatewayDirection direction;
    private final String reasonKind;
    private final Instant reopenAt;
    private final transient List<Gateway> alternatives;

    public GatewayUnavailableException(Gateway gateway, GatewayDirection direction, String message, String reasonKind,
                                       Instant reopenAt, List<Gateway> alternatives) {
        super(message);
        this.gateway = gateway;
        this.direction = direction;
        this.reasonKind = reasonKind;
        this.reopenAt = reopenAt;
        this.alternatives = alternatives;
    }

    public Gateway gateway() {
        return gateway;
    }

    public GatewayDirection direction() {
        return direction;
    }

    public String reasonKind() {
        return reasonKind;
    }

    public Instant reopenAt() {
        return reopenAt;
    }

    public List<Gateway> alternatives() {
        return alternatives;
    }
}
