package com.github.xrs.videometadata.web.dto.user;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

/**
 * Request body for explicitly setting a user's last‐login timestamp.
 *
 * @param moment timestamp to record (UTC instant)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SetLastLoginRequest(
        @JsonProperty("moment")
        Instant moment
) {
    @JsonCreator
    public SetLastLoginRequest { }
}