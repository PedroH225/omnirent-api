package br.com.omnirent.security.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record LoginDTO(
        @Schema(example = "user@example.com") String email,
        @Schema(example = "ExamplePassword42") String password) {
}
