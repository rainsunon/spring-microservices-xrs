package com.github.xrs.gateway.stepupauth.repo;

import com.github.xrs.gateway.stepupauth.domain.CountryProfileEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/** Country profile repository. */
public interface CountryProfileRepository extends JpaRepository<CountryProfileEntity, UUID> { }
