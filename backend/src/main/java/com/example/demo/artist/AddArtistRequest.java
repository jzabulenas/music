package com.example.demo.artist;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 255 matches the string columns these names are stored into, so an oversized
// value fails validation with a 400 instead of a DB truncation 500.
record AddArtistRequest(@NotBlank @Size(max = 255) String name) {}
