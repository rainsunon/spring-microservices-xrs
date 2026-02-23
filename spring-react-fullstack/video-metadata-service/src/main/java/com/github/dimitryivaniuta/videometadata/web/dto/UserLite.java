package com.github.xrs.videometadata.web.dto;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class UserLite {
    Long id;
    String username;
}