package com.homerepair.common.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** Stable JSON shape for paginated results (Spring's Page is not a stable API contract). */
@Schema(description = "One page of results")
public record PageResponse<T>(
    List<T> items,
    @Schema(description = "Zero-based page index", example = "0") int page,
    @Schema(example = "20") int size,
    @Schema(example = "42") long totalElements,
    @Schema(example = "3") int totalPages) {

  public static <E, T> PageResponse<T> from(Page<E> page, Function<E, T> mapper) {
    return new PageResponse<>(
        page.getContent().stream().map(mapper).toList(),
        page.getNumber(),
        page.getSize(),
        page.getTotalElements(),
        page.getTotalPages());
  }
}
