package com.buckme.auth;

import java.util.UUID;

public record BuckMePrincipal(UUID userId, String email, String buckTag) {
}
