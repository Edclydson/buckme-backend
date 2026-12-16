package com.buckme.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 160) String email,
            @NotBlank
            @Size(min = 3, max = 32)
            @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "BuckTag can only contain letters, numbers, dots, underscores, and hyphens")
            String buckTag,
            @NotBlank @Size(min = 6, max = 100) String password
    ) {}

    public record LoginRequest(
            @NotBlank String identifier,
            @NotBlank String password
    ) {}

    public record UserProfileResponse(
            UUID id,
            String fullName,
            String email,
            String buckTag,
            String avatarColor
    ) {}

    public record AuthResponse(
            String token,
            UserProfileResponse user
    ) {}
}
