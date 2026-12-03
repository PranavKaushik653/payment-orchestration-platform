package com.payments.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank @Size(max = 64) @Pattern(regexp = "^[A-Za-z0-9._@-]{3,64}$", message = "username may only contain letters, digits and . _ @ -")
        String username,
        @NotBlank @Size(max = 128) String password,
        @NotBlank @Size(max = 100) String businessName) {

    /** Never print credentials. */
    @Override
    public String toString() {
        return "SignupRequest[redacted]";
    }
}
