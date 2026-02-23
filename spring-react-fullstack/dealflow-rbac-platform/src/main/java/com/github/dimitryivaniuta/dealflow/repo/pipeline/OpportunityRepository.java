package com.github.xrs.dealflow.repo.pipeline;

import com.github.xrs.dealflow.domain.pipeline.Opportunity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface OpportunityRepository extends JpaRepository<Opportunity, UUID>, JpaSpecificationExecutor<Opportunity> {
}
