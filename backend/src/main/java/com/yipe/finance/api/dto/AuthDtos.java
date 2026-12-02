package com.yipe.finance.api.dto;

import jakarta.validation.constraints.NotBlank;

public final class AuthDtos {
    private AuthDtos() {}

    /** @param device nome do aparelho, para identificar o token (ex.: "Pixel 7") */
    public record LoginRequest(@NotBlank String username, @NotBlank String password, String device) {}

    public record LoginResponse(String token, String username) {}

    public record Me(String username) {}
}
