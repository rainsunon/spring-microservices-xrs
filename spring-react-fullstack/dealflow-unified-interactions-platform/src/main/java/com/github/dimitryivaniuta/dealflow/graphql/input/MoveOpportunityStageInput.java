package com.github.xrs.dealflow.graphql.input;

import com.github.xrs.dealflow.domain.pipeline.OpportunityStage;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MoveOpportunityStageInput {
    private UUID workspaceId;
    private UUID opportunityId;
    private OpportunityStage stage;
}
