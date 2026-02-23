package com.github.xrs.payment.domain.repo;

import com.github.xrs.payment.domain.model.DisputeEntity;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

public interface DisputeRepository extends ReactiveCrudRepository<DisputeEntity, Long> {
}

