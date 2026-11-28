package com.premisave.wallet.repository;

import com.premisave.wallet.entity.SavedCryptoAddress;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface SavedCryptoAddressRepository extends MongoRepository<SavedCryptoAddress, String> {

    List<SavedCryptoAddress> findByUserIdOrderByCreatedAtDesc(String userId);

    Optional<SavedCryptoAddress> findByIdAndUserId(String id, String userId);

    boolean existsByUserIdAndCurrencyAndAddress(String userId, String currency, String address);

    long countByUserId(String userId);
}
