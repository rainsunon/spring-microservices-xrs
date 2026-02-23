package com.github.xrs.videometadata.web.dto.imports;

import java.util.List;

public record VimeoVideoPage(List<ExternalVimeoResponse> data, Paging paging) {}