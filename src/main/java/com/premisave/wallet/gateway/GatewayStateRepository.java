package com.premisave.wallet.gateway;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;

public interface GatewayStateRepository extends MongoRepository<GatewayState, String> {

    /** Gateways waiting to open by themselves whose time has come. */
    List<GatewayState> findByReopenAtBefore(Instant when);
}
