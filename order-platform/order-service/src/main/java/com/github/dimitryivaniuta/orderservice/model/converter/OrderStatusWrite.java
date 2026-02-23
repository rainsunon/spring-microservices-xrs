package com.github.xrs.orderservice.model.converter;

import com.github.xrs.orderservice.model.OrderStatus;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;

@WritingConverter
public class OrderStatusWrite implements Converter<OrderStatus, Short> {
    public Short convert(OrderStatus source) {
        return source.code();
    }
}