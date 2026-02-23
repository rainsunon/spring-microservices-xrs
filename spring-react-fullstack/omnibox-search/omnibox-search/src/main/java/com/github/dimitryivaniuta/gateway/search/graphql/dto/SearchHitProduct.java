package com.github.xrs.gateway.search.graphql.dto;

import lombok.Builder;

@Builder
public record SearchHitProduct(String id, String title, String subtitle, float score, String productId) implements SearchHit {}