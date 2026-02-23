package com.github.xrs.orderservice.web.dto;

import java.util.Map;

public record UpdateCartItemRequest(
        Integer quantity,
        Map<String,String> attributes
) {}