package com.github.xrs.gateway.model.converter;

import com.github.xrs.gateway.model.UserStatus;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.*;

@WritingConverter
public class UserStatusWritingConverter implements Converter<UserStatus, Short> {
    @Override
    public Short convert(UserStatus source) {
        return source.getDbValue();
    }
}
