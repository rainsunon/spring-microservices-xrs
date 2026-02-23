package com.github.xrs.videometadata.web.dto.imports;

import com.fasterxml.jackson.annotation.JsonProperty;

public record SearchVideoItem(
        @JsonProperty("id") VideoId id) {}