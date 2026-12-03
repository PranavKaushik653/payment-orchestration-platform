package com.payments.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(max = 64) @Pattern(regexp = "^[A-Za-z0-9._@-]{3,64}$", message = "username has invalid characters")
        String username,
        @NotBlank @Size(max = 128) String password) {

    /** Never print credentials. */
    @Override
    public String toString() {
        return "LoginRequest[redacted]";
    }
}
