package dev.moon5.dumm2.board;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record PostForm(
        @NotBlank @Size(max = 120) String title,
        @NotBlank @Size(max = 10000) String body
) {}
