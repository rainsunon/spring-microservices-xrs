package com.github.xrs.payment.domain.repo;

import com.github.xrs.payment.domain.model.RefundEntity;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

public interface RefundRepository extends ReactiveCrudRepository<RefundEntity, Long> {
}
