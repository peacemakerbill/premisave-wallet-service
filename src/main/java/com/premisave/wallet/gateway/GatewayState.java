package com.premisave.wallet.gateway;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * What an administrator or finance decided about one gateway. A gateway with no document is fully open. The document id is
 * the gateway code, so there is never more than one per gateway.
 */
@Data
@Document(collection = "gateway_states")
public class GatewayState {

    /** Customers may add money through this gateway. */
    public static final String NOTICE_NONE = "NONE";
    /** Email the people who used the gateway lately. */
    public static final String NOTICE_RECENT = "RECENT";
    /** Email every wallet owner. */
    public static final String NOTICE_ALL = "ALL";

    @Id
    private String id;

    private boolean depositsOpen = true;
    private boolean withdrawalsOpen = true;

    /** OUTAGE, MAINTENANCE, SLOW, SECURITY or OTHER. Shown to customers as a short heading. */
    private String reasonKind;

    /** What customers read. Plain text, at most 300 characters. */
    private String message;

    /** When the gateway opens again by itself. Also shown to customers as the time to expect it back. */
    private Instant reopenAt;

    /** Who is emailed when the gateway is switched off: NONE, RECENT or ALL. */
    private String notifyCustomers = NOTICE_NONE;

    /** Email the same people again when the gateway is open. */
    private boolean notifyOnReopen;

    /** Email staff when the gateway is switched off or on. */
    private boolean alertStaff = true;

    private Instant closedAt;
    private String closedBy;
    private Instant updatedAt;
    private String updatedBy;

    private Instant lastNoticeAt;
    private int lastNoticeCount;

    public boolean closed() {
        return !depositsOpen || !withdrawalsOpen;
    }

    public boolean open(GatewayDirection direction) {
        return direction == GatewayDirection.DEPOSIT ? depositsOpen : withdrawalsOpen;
    }
}
