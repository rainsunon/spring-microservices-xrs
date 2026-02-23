package com.github.xrs.payment.api.dto;

import lombok.Value;

@Value
public class Amount {
    String currency;
    Long value;
}