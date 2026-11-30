package com.premisave.wallet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/** A phone number whose registered name the person wants to see before using it. */
@Data
public class PhoneOwnerRequest {

    /** Accepts 07XXXXXXXX, 01XXXXXXXX, 254XXXXXXXXX or +254XXXXXXXXX. Spaces are ignored. */
    @NotBlank
    @Pattern(
            regexp = "^\\+?[0-9 ]{9,15}$",
            message = "Enter a valid M-Pesa number such as 07XXXXXXXX or 2547XXXXXXXX"
    )
    private String phoneNumber;
}
