package com.github.xrs.videometadata.domain.repository.projection;

import com.github.xrs.videometadata.domain.model.VideoProvider;

/**
 * Row projection for "count per provider" query.
 */
public interface ProviderCountRow {
    VideoProvider getProvider();
    Long          getCnt();
}

