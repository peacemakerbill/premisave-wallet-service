package com.premisave.wallet.dto;

import lombok.Data;

/** A crypto address to keep for withdrawals. Everything is checked in CryptoAddressService, so the messages are plain. */
@Data
public class SaveCryptoAddressRequest {

    /** Optional. The coin's name is used when it is empty. */
    private String label;

    /** The NOWPayments currency code, for example btc, eth or usdttrc20. */
    private String currency;

    private String address;

    /** Optional tag or memo, for the coins that need one. */
    private String memo;
}
