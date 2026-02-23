package com.github.xrs.dealflow.service.listing;

import com.github.xrs.dealflow.domain.customer.Customer;
import com.github.xrs.dealflow.domain.listing.Listing;
import com.github.xrs.dealflow.domain.listing.ListingStatus;
import com.github.xrs.dealflow.domain.workspace.Workspace;
import com.github.xrs.dealflow.graphql.input.CreateListingInput;
import com.github.xrs.dealflow.graphql.input.DeleteListingInput;
import com.github.xrs.dealflow.graphql.input.ListingFilterInput;
import com.github.xrs.dealflow.graphql.input.UpdateListingInput;
import com.github.xrs.dealflow.repo.customer.CustomerRepository;
import com.github.xrs.dealflow.repo.listing.ListingRepository;
import com.github.xrs.dealflow.repo.workspace.WorkspaceRepository;
import com.github.xrs.dealflow.service.TextNormalizer;
import com.github.xrs.dealflow.service.exception.BadRequestException;
import com.github.xrs.dealflow.service.exception.NotFoundException;
import com.github.xrs.dealflow.service.spec.ListingSpecifications;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ListingServiceImpl implements ListingService {

    private final ListingRepository listingRepository;
    private final WorkspaceRepository workspaceRepository;
    private final CustomerRepository customerRepository;

    @Override
    @Transactional(readOnly = true)
    public Page<Listing> search(UUID workspaceId, ListingFilterInput filter, Pageable pageable) {
        Specification<Listing> spec = ListingSpecifications.byFilter(workspaceId, filter);
        return listingRepository.findAll(spec, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Listing get(UUID workspaceId, UUID listingId) {
        Listing listing = listingRepository.findById(listingId)
            .orElseThrow(() -> new NotFoundException("listing not found"));
        if (!listing.getWorkspace().getId().equals(workspaceId)) {
            throw new NotFoundException("listing not found");
        }
        return listing;
    }

    @Override
    @Transactional
    public Listing create(CreateListingInput input) {
        if (input == null) {
            throw new BadRequestException("input is required");
        }
        Workspace workspace = workspaceRepository.findById(input.getWorkspaceId())
            .orElseThrow(() -> new NotFoundException("workspace not found"));

        Listing listing = new Listing();
        listing.setWorkspace(workspace);
        listing.setTitle(requireNonBlank(input.getTitle(), "title"));
        listing.setCity(requireNonBlank(input.getCity(), "city"));
        listing.setCityNormalized(TextNormalizer.normalize(listing.getCity()));
        listing.setAskingPrice(input.getAskingPrice());
        listing.setStatus(input.getStatus());

        if (input.getCustomerId() != null) {
            Customer customer = customerRepository.findById(input.getCustomerId())
                .orElseThrow(() -> new NotFoundException("customer not found"));
            listing.setCustomer(customer);
        }

        return listingRepository.save(listing);
    }

    @Override
    @Transactional
    public Listing update(UpdateListingInput input) {
        if (input == null) {
            throw new BadRequestException("input is required");
        }
        Listing listing = get(input.workspaceId(), input.listingId());

        if (input.title() != null) {
            listing.setTitle(requireNonBlank(input.title(), "title"));
        }
        if (input.city() != null) {
            listing.setCity(requireNonBlank(input.city(), "city"));
            listing.setCityNormalized(TextNormalizer.normalize(listing.getCity()));
        }
        if (input.askingPrice() != null) {
            listing.setAskingPrice(input.askingPrice());
        }
        if (input.status() != null) {
            listing.setStatus(input.status());
        }

        boolean clearCustomer = Boolean.TRUE.equals(input.clearCustomer());
        if (clearCustomer) {
            listing.setCustomer(null);
        } else if (input.customerId() != null) {
            Customer customer = customerRepository.findById(input.customerId())
                .orElseThrow(() -> new NotFoundException("customer not found"));
            listing.setCustomer(customer);
        }

        return listingRepository.save(listing);
    }

    @Override
    @Transactional
    public Listing delete(DeleteListingInput input) {
        if (input == null) {
            throw new BadRequestException("input is required");
        }
        Listing listing = get(input.workspaceId(), input.listingId());
        listing.setStatus(ListingStatus.ARCHIVED);
        return listingRepository.save(listing);
    }

    @Override
    @Transactional
    public Listing publish(UUID workspaceId, UUID listingId) {
        Listing listing = get(workspaceId, listingId);
        listing.setStatus(ListingStatus.PUBLISHED);
        return listingRepository.save(listing);
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(field + " is required");
        }
        return value.trim();
    }
}
