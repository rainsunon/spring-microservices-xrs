package com.github.xrs.videometadata.web.dto.imports;

import java.util.List;

public record PlaylistResponse(List<PlaylistItem> items, String nextPageToken) {}