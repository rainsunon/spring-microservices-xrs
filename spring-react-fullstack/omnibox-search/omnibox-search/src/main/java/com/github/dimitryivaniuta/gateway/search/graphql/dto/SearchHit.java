package com.github.xrs.gateway.search.graphql.dto;

public interface SearchHit {
    String id();
    String title();
    String subtitle();
    float  score();
}