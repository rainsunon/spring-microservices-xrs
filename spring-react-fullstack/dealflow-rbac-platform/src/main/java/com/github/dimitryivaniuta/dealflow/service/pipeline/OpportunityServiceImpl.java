package com.github.xrs.dealflow.service.pipeline;

import com.github.xrs.dealflow.domain.customer.Customer;
import com.github.xrs.dealflow.domain.pipeline.Opportunity;
import com.github.xrs.dealflow.domain.pipeline.OpportunityStage;
import com.github.xrs.dealflow.domain.workspace.Workspace;
import com.github.xrs.dealflow.domain.workspace.WorkspaceMember;
import com.github.xrs.dealflow.graphql.input.CreateOpportunityInput;
import com.github.xrs.dealflow.graphql.input.OpportunityFilterInput;
import com.github.xrs.dealflow.repo.customer.CustomerRepository;
import com.github.xrs.dealflow.repo.pipeline.OpportunityRepository;
import com.github.xrs.dealflow.repo.workspace.WorkspaceMemberRepository;
import com.github.xrs.dealflow.repo.workspace.WorkspaceRepository;
import com.github.xrs.dealflow.service.exception.BadRequestException;
import com.github.xrs.dealflow.service.exception.NotFoundException;
import com.github.xrs.dealflow.service.spec.OpportunitySpecifications;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OpportunityServiceImpl implements OpportunityService {

    private final OpportunityRepository opportunityRepository;
    private final WorkspaceRepository workspaceRepository;
    private final CustomerRepository customerRepository;
    private final WorkspaceMemberRepository memberRepository;

    @Override
    @Transactional(readOnly = true)
    public Page<Opportunity> search(UUID workspaceId, OpportunityFilterInput filter, Pageable pageable) {
        Specification<Opportunity> spec = OpportunitySpecifications.byFilter(workspaceId, filter);
        return opportunityRepository.findAll(spec, pageable);
    }

    @Override
    @Transactional
    public Opportunity create(CreateOpportunityInput input) {
        if (input == null) {
            throw new BadRequestException("input is required");
        }
        Workspace workspace = workspaceRepository.findById(input.getWorkspaceId())
            .orElseThrow(() -> new NotFoundException("workspace not found"));

        Opportunity opp = new Opportunity();
        opp.setWorkspace(workspace);
        opp.setTitle(requireNonBlank(input.getTitle(), "title"));
        opp.setAmount(input.getAmount());
        opp.setExpectedCloseDate(input.getExpectedCloseDate());

        if (input.getCustomerId() != null) {
            Customer customer = customerRepository.findById(input.getCustomerId())
                .orElseThrow(() -> new NotFoundException("customer not found"));
            opp.setCustomer(customer);
        }

        if (input.getOwnerMemberId() != null) {
            WorkspaceMember owner = memberRepository.findById(input.getOwnerMemberId())
                .orElseThrow(() -> new NotFoundException("owner member not found"));
            opp.setOwner(owner);
        }

        return opportunityRepository.save(opp);
    }

    @Override
    @Transactional
    public Opportunity moveStage(UUID workspaceId, UUID opportunityId, OpportunityStage stage) {
        Opportunity opp = opportunityRepository.findById(opportunityId)
            .orElseThrow(() -> new NotFoundException("opportunity not found"));
        if (!opp.getWorkspace().getId().equals(workspaceId)) {
            throw new NotFoundException("opportunity not found");
        }
        opp.setStage(stage);
        return opportunityRepository.save(opp);
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(field + " is required");
        }
        return value.trim();
    }
}
