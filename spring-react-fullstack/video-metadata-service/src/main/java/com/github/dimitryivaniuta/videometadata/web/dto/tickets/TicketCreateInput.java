package com.github.xrs.videometadata.web.dto.tickets;

import com.github.xrs.videometadata.model.TicketPriority;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TicketCreateInput {
    private String title;
    private String description;
    private TicketPriority priority;
}