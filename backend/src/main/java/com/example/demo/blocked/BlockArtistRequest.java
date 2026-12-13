package com.example.demo.blocked;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 255 matches the column these names are stored into, as with `AddArtistRequest`.
record BlockArtistRequest(@NotBlank @Size(max = 255) String name) {}
