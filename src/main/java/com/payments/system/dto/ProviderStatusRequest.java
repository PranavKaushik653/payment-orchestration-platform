package com.payments.system.dto;

import com.payments.system.enums.ProviderHealthStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter @Setter @NoArgsConstructor
public class ProviderStatusRequest {
    @NotNull private ProviderHealthStatus status;
}