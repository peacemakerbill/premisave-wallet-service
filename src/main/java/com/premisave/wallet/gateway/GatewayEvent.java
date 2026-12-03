package com.premisave.wallet.gateway;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** One line of the history of a gateway: who switched it, when, to what, and how many people were told. */
@Data
@Document(collection = "gateway_events")
public class GatewayEvent {

    @Id
    private String id;

    @Indexed
    private String gateway;

    /** SWITCHED_OFF, CHANGED, SWITCHED_ON, AUTO_SWITCHED_ON or NOTICE_SENT. */
    private String action;

    private boolean depositsOpen;
    private boolean withdrawalsOpen;
    private String reasonKind;
    private String message;
    private Instant reopenAt;

    /** The staff account, or "system" for an automatic reopening. */
    private String actor;
    private Instant at;

    /** People emailed by this step. Zero when no notice went out. */
    private int notified;
    private String noticeKind;
}
