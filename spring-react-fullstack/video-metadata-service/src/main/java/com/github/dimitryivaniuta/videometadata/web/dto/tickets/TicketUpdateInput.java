package com.github.xrs.videometadata.web.dto.tickets;

import com.github.xrs.videometadata.model.TicketStatus;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TicketUpdateInput {
    private Long id;
    private TicketStatus status;
    private Long assigneeId; // nullable (unassign if null present)
}