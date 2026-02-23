package com.github.xrs.videometadata.service;

import com.github.xrs.videometadata.config.VideoProvidersProperties;
import com.github.xrs.videometadata.model.VideoProvider;
import com.github.xrs.videometadata.web.dto.imports.VideoResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface VideoService {
    Flux<VideoResponse> list(int page, int size);
    Mono<VideoResponse> getById(Long id);

    /**
     * Import metadata for one external video ID from the given provider.
     */
    Mono<VideoResponse> importVideo(VideoProvider provider,
                                    String externalVideoId);

    // Import *all* videos by publisher name
    Flux<VideoResponse> importVideosByPublisher(VideoProvider provider, String publisherName);

}
