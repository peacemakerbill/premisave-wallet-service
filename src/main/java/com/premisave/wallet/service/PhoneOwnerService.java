package com.premisave.wallet.service;

import com.premisave.wallet.config.MpesaConfig;
import com.premisave.wallet.dto.PhoneOwnerResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lets a person see the name registered on a phone number. Each person may check a limited number of numbers an hour
 * (mpesa.daraja.b2c-hakikisha.max-checks-per-hour), so the lookup cannot be used to scan numbers for names.
 */
@Service
@RequiredArgsConstructor
public class PhoneOwnerService {

    private static final Duration WINDOW = Duration.ofHours(1);

    private final MpesaService mpesaService;
    private final MpesaConfig config;
    private final Map<String, Deque<Instant>> recent = new ConcurrentHashMap<>();

    /** Thrown when a person has used all their checks for the hour. */
    public static class TooManyChecksException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public TooManyChecksException(String message) {
            super(message);
        }
    }

    public PhoneOwnerResponse check(String userId, String phone) {
        takeTurn(userId);
        return mpesaService.lookupPhoneOwner(phone);
    }

    private void takeTurn(String userId) {
        int limit = Math.max(1, config.getB2cHakikisha().getMaxChecksPerHour());
        Deque<Instant> mine = recent.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (mine) {
            Instant now = Instant.now();
            while (!mine.isEmpty() && mine.peekFirst().isBefore(now.minus(WINDOW))) {
                mine.pollFirst();
            }
            if (mine.size() >= limit) {
                long minutes = Math.max(1, Duration.between(now, mine.peekFirst().plus(WINDOW)).toMinutes());
                throw new TooManyChecksException("You have checked " + limit + " numbers in the last hour. Try again in about " + minutes + (minutes == 1 ? " minute." : " minutes."));
            }
            mine.addLast(now);
        }
    }
}
