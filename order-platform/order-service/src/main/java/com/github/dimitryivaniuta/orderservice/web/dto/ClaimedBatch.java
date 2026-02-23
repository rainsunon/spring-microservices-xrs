package com.github.xrs.orderservice.web.dto;

import java.util.List;

public record ClaimedBatch(
        List<OutboxRow> rows,
        int attemptsAfterLease
) {
}
