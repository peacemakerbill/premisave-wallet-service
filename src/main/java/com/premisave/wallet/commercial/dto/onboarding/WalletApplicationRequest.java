package com.premisave.wallet.commercial.dto.onboarding;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** What a wallet owner types to start a merchant application from the Premisave app. The rest is filled in on the form. */
public record WalletApplicationRequest(
        @NotBlank @Size(max = 160) String businessName,
        @Size(max = 160) String tradingName,
        @NotBlank @Size(min = 2, max = 2, message = "must be a 2 letter country code") String country,
        @Size(max = 120) String contactName,
        @Email @Size(max = 160) String contactEmail,
        @Size(max = 20) String contactPhone,
        @Size(min = 3, max = 3) String defaultCurrency) {
}
