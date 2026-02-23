package com.github.xrs.videometadata.web.dto.imports;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ChannelId(
        @JsonProperty("channelId") String channelId) {}