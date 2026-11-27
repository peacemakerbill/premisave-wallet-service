package com.premisave.wallet.repository;

import com.premisave.wallet.entity.CallbackEvent;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CallbackEventRepository extends MongoRepository<CallbackEvent, String> {
}
