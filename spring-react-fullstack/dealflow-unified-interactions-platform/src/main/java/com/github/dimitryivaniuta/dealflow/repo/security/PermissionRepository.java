package com.github.xrs.dealflow.repo.security;

import com.github.xrs.dealflow.domain.security.Permission;
import com.github.xrs.dealflow.domain.security.PermissionCode;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PermissionRepository extends JpaRepository<Permission, UUID> {
    Optional<Permission> findByCode(PermissionCode code);
}
