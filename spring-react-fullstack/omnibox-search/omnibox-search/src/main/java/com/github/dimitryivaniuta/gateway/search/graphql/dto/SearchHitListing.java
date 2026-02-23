package com.github.xrs.gateway.search.graphql.dto;


import lombok.Builder;

@Builder
public record SearchHitListing(String id, String title, String subtitle, float score,
                               String listingId, String mlsId) implements SearchHit {
}