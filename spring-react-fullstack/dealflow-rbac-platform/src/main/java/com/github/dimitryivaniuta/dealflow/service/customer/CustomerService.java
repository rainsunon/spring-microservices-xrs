package com.github.xrs.dealflow.service.customer;

import com.github.xrs.dealflow.domain.customer.Customer;
import com.github.xrs.dealflow.domain.customer.CustomerStatus;
import com.github.xrs.dealflow.graphql.input.CreateCustomerInput;
import com.github.xrs.dealflow.graphql.input.CustomerFilterInput;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CustomerService {
    Page<Customer> search(UUID workspaceId, CustomerFilterInput filter, Pageable pageable);
    Customer create(CreateCustomerInput input);
    Customer updateStatus(UUID workspaceId, UUID customerId, CustomerStatus status);
}
