package com.github.xrs.videometadata.domain.repository.projection;

import com.github.xrs.videometadata.domain.model.VideoProvider;

public interface ProviderAvgDurationRow {
    VideoProvider getProvider();
    Double        getAvg();   // AVG returns double in Postgres
}
