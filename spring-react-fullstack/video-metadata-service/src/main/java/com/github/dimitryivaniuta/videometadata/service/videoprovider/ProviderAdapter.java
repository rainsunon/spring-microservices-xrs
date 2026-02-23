package com.github.xrs.videometadata.service.videoprovider;

import com.github.xrs.videometadata.web.dto.imports.Metadata;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ProviderAdapter {

    /** Fetch one video’s metadata by its external ID. */
    Mono<Metadata> fetch(String externalVideoId);

    /** Fetch all videos for a publisher; default = unsupported. */
    default Flux<Metadata> fetchByPublisher(String publisherName) {
        return Flux.error(new UnsupportedOperationException(
                "Bulk fetch not supported by this provider"));
    }

}