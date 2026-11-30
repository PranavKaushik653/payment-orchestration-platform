package com.payments.system.dto;

import lombok.AllArgsConstructor;
import lombok.Data;


@Data
@AllArgsConstructor
public class ProviderResult {
    public enum Status { SUCCEEDED, FAILED, PROCESSING }

    private final Status status;
    private final String providerTransactionId;
    private final String errorCode;
    private final String errorMessage;

    public static ProviderResult succeeded(String txnId) { return new ProviderResult(Status.SUCCEEDED, txnId, null, null); }
    public static ProviderResult processing(String txnId) { return new ProviderResult(Status.PROCESSING, txnId, null, null); }
    public static ProviderResult failed(String code, String message) { return new ProviderResult(Status.FAILED, null, code, message); }
}