package com.premisave.wallet.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The name registered on a phone number. Safaricom hides most of the middle and last names (for example "John M****** M******"),
 * and that is passed on as it comes, so nothing more than Safaricom allows is ever shown.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PhoneOwnerResponse {
    private boolean found;
    /** The number as it was checked, in 254XXXXXXXXX form. */
    private String phoneNumber;
    private String firstName;
    private String middleName;
    private String lastName;
    /** The three names joined, ready to show. */
    private String displayName;
    /** A sentence for the person: what was found, or why nothing was. */
    private String message;
}
