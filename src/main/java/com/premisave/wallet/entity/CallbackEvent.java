package com.premisave.wallet.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * One callback or webhook that a payment provider sent to this service, or one that a simulation produced, with what the
 * service did about it. Staff read these in the app instead of searching the log. Old events are removed after 30 days.
 */
@Data
@Document(collection = "callback_events")
public class CallbackEvent {

    @Id
    private String id;

    /** MPESA, STRIPE, PAYPAL, FLUTTERWAVE, NOWPAYMENTS or COMMERCIAL. */
    private String provider;

    /** What the callback was, for example C2B_VALIDATION, C2B_CONFIRMATION, BALANCE_RESULT or WEBHOOK. */
    private String kind;

    /** PROVIDER for a real call, SIMULATED when this service made the call itself for a test. */
    private String source = "PROVIDER";

    private String path;
    private Integer httpStatus;

    /** ACCEPTED, REJECTED, PROCESSED, DUPLICATE, SUCCESS, FAILED, TIMEOUT, ERROR or RECEIVED. */
    private String outcome;

    /** The service's own words about what it did, for example why a payment was refused. */
    private String note;

    /** The fields worth reading first: ids, account, amount, result code and description. */
    private Map<String, Object> summary;

    /** The body as received, cut at 16,000 characters. */
    private String payload;

    /** What the service answered, cut at 2,000 characters. */
    private String response;

    private String remoteAddress;
    private Long durationMs;

    @Indexed(expireAfterSeconds = 2592000)
    private LocalDateTime createdAt;
}
