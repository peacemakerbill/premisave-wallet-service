package com.premisave.wallet.service;

import com.premisave.wallet.dto.SaveCryptoAddressRequest;
import com.premisave.wallet.entity.SavedCryptoAddress;
import com.premisave.wallet.repository.SavedCryptoAddressRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The crypto addresses a person keeps for withdrawals. The address is only checked for a sensible shape, because each
 * coin has its own format and NOWPayments is the one that decides whether a payout address is valid. Nothing is sent
 * anywhere from here.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CryptoAddressService {

    private static final int MAX_PER_USER = 20;
    private static final Pattern CURRENCY = Pattern.compile("^[a-z0-9]{2,20}$");
    private static final Pattern ADDRESS = Pattern.compile("^[A-Za-z0-9:_.\\-]{10,120}$");

    private final SavedCryptoAddressRepository addresses;

    public List<SavedCryptoAddress> list(String userId) {
        return addresses.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public SavedCryptoAddress add(String userId, SaveCryptoAddressRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Enter the coin and the address.");
        }
        String currency = clean(request.getCurrency()).toLowerCase(Locale.ROOT);
        if (!CURRENCY.matcher(currency).matches()) {
            throw new IllegalArgumentException("Choose the coin this address is for.");
        }
        String address = clean(request.getAddress());
        if (!ADDRESS.matcher(address).matches()) {
            throw new IllegalArgumentException("That address does not look right. Copy it again from your wallet, without spaces.");
        }
        String label = clean(request.getLabel());
        if (label.length() > 40) {
            throw new IllegalArgumentException("Keep the name to 40 characters or fewer.");
        }
        String memo = clean(request.getMemo());
        if (memo.length() > 40) {
            throw new IllegalArgumentException("The memo or tag is too long.");
        }
        if (addresses.existsByUserIdAndCurrencyAndAddress(userId, currency, address)) {
            throw new IllegalArgumentException("You already saved this address for this coin.");
        }
        if (addresses.countByUserId(userId) >= MAX_PER_USER) {
            throw new IllegalArgumentException("You can keep up to " + MAX_PER_USER + " addresses. Remove one to add another.");
        }
        SavedCryptoAddress saved = new SavedCryptoAddress();
        saved.setUserId(userId);
        saved.setCurrency(currency);
        saved.setAddress(address);
        saved.setLabel(label.isEmpty() ? currency.toUpperCase(Locale.ROOT) : label);
        saved.setMemo(memo.isEmpty() ? null : memo);
        saved.setCreatedAt(LocalDateTime.now());
        saved = addresses.save(saved);
        log.info("Crypto address saved: userId={} currency={}", userId, currency);
        return saved;
    }

    public void remove(String userId, String id) {
        SavedCryptoAddress found = addresses.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new IllegalArgumentException("That address was not found."));
        addresses.delete(found);
        log.info("Crypto address removed: userId={} currency={}", userId, found.getCurrency());
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }
}
