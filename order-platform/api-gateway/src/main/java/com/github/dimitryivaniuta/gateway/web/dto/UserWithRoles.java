package com.github.xrs.gateway.web.dto;

import com.github.xrs.gateway.model.UserEntity;

import java.util.List;

/**
 * Internal aggregation of user and roles.
 */
public record UserWithRoles(UserEntity user, List<String> roles) { }