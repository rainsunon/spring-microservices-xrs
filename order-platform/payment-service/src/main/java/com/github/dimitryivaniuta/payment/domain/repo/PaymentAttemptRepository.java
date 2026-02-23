package com.github.xrs.payment.domain.repo;

import com.github.xrs.payment.domain.model.PaymentAttemptEntity;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

public interface PaymentAttemptRepository extends ReactiveCrudRepository<PaymentAttemptEntity, Long> {
}

