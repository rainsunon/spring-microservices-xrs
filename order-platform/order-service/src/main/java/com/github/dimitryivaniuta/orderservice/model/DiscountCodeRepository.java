package com.github.xrs.orderservice.model;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;

public interface DiscountCodeRepository extends ReactiveCrudRepository<DiscountCodeEntity, String> {
}