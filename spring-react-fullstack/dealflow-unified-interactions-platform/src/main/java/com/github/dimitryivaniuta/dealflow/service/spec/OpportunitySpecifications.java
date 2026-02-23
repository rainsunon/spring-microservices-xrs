package com.github.xrs.dealflow.service.spec;

import com.github.xrs.dealflow.domain.pipeline.Opportunity;
import com.github.xrs.dealflow.domain.pipeline.OpportunityStage;
import com.github.xrs.dealflow.graphql.input.OpportunityFilterInput;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

public final class OpportunitySpecifications {

    private OpportunitySpecifications() {}

    public static Specification<Opportunity> forWorkspace(UUID workspaceId) {
        return (root, query, cb) -> cb.equal(root.get("workspace").get("id"), workspaceId);
    }

    public static Specification<Opportunity> byFilter(UUID workspaceId, OpportunityFilterInput filter) {
        Specification<Opportunity> spec = forWorkspace(workspaceId);

        // Production-friendly default: hide soft-deleted rows unless explicitly filtered by stage.
        if (filter == null || filter.getStage() == null) {
            spec = spec.and(notArchived());
        }

        if (filter == null) {
            return spec;
        }

        OpportunityStage stage = filter.getStage();
        if (stage != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("stage"), stage));
        }

        UUID ownerMemberId = filter.getOwnerMemberId();
        if (ownerMemberId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("owner").get("id"), ownerMemberId));
        }

        BigDecimal min = filter.getMinAmount();
        if (min != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("amount"), min));
        }

        BigDecimal max = filter.getMaxAmount();
        if (max != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("amount"), max));
        }

        return spec;
    }

    public static Specification<Opportunity> notArchived() {
        return (root, query, cb) -> cb.notEqual(root.get("stage"), OpportunityStage.ARCHIVED);
    }
}
