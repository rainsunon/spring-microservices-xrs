package com.github.xrs.payment.domain.repo;

import com.github.xrs.payment.domain.model.CaptureEntity;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

public interface CaptureRepository extends ReactiveCrudRepository<CaptureEntity, Long> {
}

