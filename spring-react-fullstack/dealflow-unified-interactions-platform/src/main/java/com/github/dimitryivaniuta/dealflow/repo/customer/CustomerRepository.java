package com.github.xrs.dealflow.repo.customer;

import com.github.xrs.dealflow.domain.customer.Customer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CustomerRepository extends JpaRepository<Customer, UUID>, JpaSpecificationExecutor<Customer> {

    Optional<Customer> findByIdAndWorkspace_Id(UUID id, UUID workspaceId);
}
