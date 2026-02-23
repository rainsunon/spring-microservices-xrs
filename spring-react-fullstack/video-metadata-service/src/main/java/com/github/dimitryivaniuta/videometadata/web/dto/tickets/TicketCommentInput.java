package com.github.xrs.videometadata.web.dto.tickets;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TicketCommentInput {
    private Long ticketId;
    private String body;
}