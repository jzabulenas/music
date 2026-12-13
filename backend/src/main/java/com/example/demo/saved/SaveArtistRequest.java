package com.example.demo.saved;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

// 255 matches the columns this data is stored into, as with `AddArtistRequest`.
record SaveArtistRequest(
  @NotBlank @Size(max = 255) String name,
  @Nullable @Size(max = 255) String genre
) {}
