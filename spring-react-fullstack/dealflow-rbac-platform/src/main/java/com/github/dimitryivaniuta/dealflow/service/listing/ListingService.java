package com.github.xrs.dealflow.service.listing;

import com.github.xrs.dealflow.domain.listing.Listing;
import com.github.xrs.dealflow.graphql.input.CreateListingInput;
import com.github.xrs.dealflow.graphql.input.ListingFilterInput;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ListingService {
    Page<Listing> search(UUID workspaceId, ListingFilterInput filter, Pageable pageable);
    Listing create(CreateListingInput input);
    Listing publish(UUID workspaceId, UUID listingId);
}
