package com.github.xrs.dealflow.repo.security;

import com.github.xrs.dealflow.domain.security.Role;
import com.github.xrs.dealflow.domain.security.RoleKey;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, UUID> {
    Optional<Role> findByRoleKey(RoleKey roleKey);
}
