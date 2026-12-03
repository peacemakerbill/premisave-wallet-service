package com.premisave.wallet.exception;

import org.springframework.http.HttpStatus;

/**
 * A payment provider (PayPal and the like) refused a call or could not be reached. The message is written for the
 * person using the app and goes back to them as it is. What the provider really said is kept in {@link #getDetail()}
 * for the log, so nothing useful is lost and no stack trace is printed for a problem that is not a bug.
 */
public class PaymentProviderException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String provider;
    private final String detail;
    private final HttpStatus status;

    public PaymentProviderException(String provider, HttpStatus status, String userMessage, String detail) {
        super(userMessage);
        this.provider = provider;
        this.status = status;
        this.detail = detail;
    }

    public PaymentProviderException(String provider, HttpStatus status, String userMessage, String detail, Throwable cause) {
        super(userMessage, cause);
        this.provider = provider;
        this.status = status;
        this.detail = detail;
    }

    public String getProvider() {
        return provider;
    }

    /** What the provider said, or what went wrong, for the log. Never shown to the user. */
    public String getDetail() {
        return detail;
    }

    public HttpStatus getStatus() {
        return status;
    }

    /** The provider could not be reached or answered with something unreadable. */
    public static PaymentProviderException unreachable(String provider, String action, Throwable cause) {
        if (cause instanceof PaymentProviderException known) {
            return known;
        }
        return new PaymentProviderException(provider, HttpStatus.BAD_GATEWAY,
                provider + " is not responding right now. Please try again in a moment.",
                action + " failed: " + cause, cause);
    }
}
