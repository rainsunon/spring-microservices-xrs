package com.github.xrs.videometadata.web.dto.imports;

import com.fasterxml.jackson.annotation.JsonProperty;

public record SearchChannelItem(
        @JsonProperty("id") ChannelId id) {}