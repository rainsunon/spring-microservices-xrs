package com.github.xrs.payment.domain.repo;

import com.github.xrs.payment.domain.model.LedgerEntryEntity;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

public interface LedgerEntryRepository extends ReactiveCrudRepository<LedgerEntryEntity, Long> {
}
