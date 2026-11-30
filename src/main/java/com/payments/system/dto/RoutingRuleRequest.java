package com.payments.system.dto;

import com.payments.system.enums.Provider;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter @Setter @NoArgsConstructor
public class RoutingRuleRequest {
    /** Priority order: first = primary, rest = fallbacks. */
    @NotEmpty private List<Provider> providers;
}