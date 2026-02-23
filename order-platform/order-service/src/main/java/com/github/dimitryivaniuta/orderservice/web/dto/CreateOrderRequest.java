package com.github.xrs.orderservice.web.dto;

import java.math.BigDecimal;

public record CreateOrderRequest(BigDecimal totalAmount) {}