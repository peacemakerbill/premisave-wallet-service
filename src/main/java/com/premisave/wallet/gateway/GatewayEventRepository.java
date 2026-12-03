package com.premisave.wallet.gateway;

import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface GatewayEventRepository extends MongoRepository<GatewayEvent, String> {

    List<GatewayEvent> findByGatewayOrderByAtDesc(String gateway, Pageable pageable);

    List<GatewayEvent> findAllByOrderByAtDesc(Pageable pageable);
}
