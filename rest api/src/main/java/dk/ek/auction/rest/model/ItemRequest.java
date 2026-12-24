package dk.ek.auction.rest.model;

import jakarta.validation.constraints.*;

public record ItemRequest(
        @NotBlank @Size(max = 120) @Pattern(regexp = "[^<>\\p{Cntrl}]+") String title,
        @NotBlank @Size(max = 1000) @Pattern(regexp = "[^<>\\p{Cntrl}]+") String description,
        @NotNull @Positive Long categoryId,
        @NotNull @Positive @Max(1000000000) Long startingPriceOre
) { }
