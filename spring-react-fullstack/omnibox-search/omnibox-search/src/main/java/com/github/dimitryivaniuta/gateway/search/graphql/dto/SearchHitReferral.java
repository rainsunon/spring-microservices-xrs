package com.github.xrs.gateway.search.graphql.dto;

import lombok.Builder;

@Builder
public record SearchHitReferral(String id, String title, String subtitle, float score, String referralId) implements SearchHit {}