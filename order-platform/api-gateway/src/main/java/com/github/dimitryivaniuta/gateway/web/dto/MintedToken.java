package com.github.xrs.gateway.web.dto;

import java.time.Duration;

/**
 * Value object for minted token details.
 */
public record MintedToken(String accessToken, Duration expiresIn) { }