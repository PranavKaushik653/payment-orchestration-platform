package com.payments.system.service;

import com.payments.system.dto.PaymentResponse;
import com.payments.system.dto.RefundRequest;
import com.payments.system.enums.PaymentStatus;
import com.payments.system.exception.PaymentExceptions.InvalidRequestException;
import com.payments.system.exception.PaymentExceptions.PaymentNotFoundException;
import com.payments.system.exception.PaymentExceptions.RefundNotAllowedException;
import com.payments.system.model.Merchant;
import com.payments.system.model.Payment;
import com.payments.system.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RefundService {

    private final PaymentRepository paymentRepository;
    private final PaymentLifecycle lifecycle;

    /** Row-locked so concurrent refunds can't over-refund. Event is published after commit. */
    @Transactional
    public PaymentResponse refund(Merchant merchant, UUID paymentId, RefundRequest req) {
        Payment p = paymentRepository.findByIdForUpdate(paymentId)
                .filter(x -> x.getMerchantId().equals(merchant.getId()))
                .orElseThrow(() -> new PaymentNotFoundException(paymentId.toString()));

        if (p.getStatus() != PaymentStatus.SUCCEEDED && p.getStatus() != PaymentStatus.PARTIAL_REFUNDED) {
            throw new RefundNotAllowedException("Payment in status " + p.getStatus() + " cannot be refunded.");
        }

        BigDecimal remaining = p.getAmount().subtract(p.getRefundedAmount());
        BigDecimal amount = (req != null && req.getAmount() != null) ? req.getAmount() : remaining;
        if (amount.signum() <= 0) throw new InvalidRequestException("Refund amount must be positive.");
        if (amount.compareTo(remaining) > 0) {
            throw new RefundNotAllowedException("Refund exceeds refundable balance of " + remaining.toPlainString());
        }

        BigDecimal total = p.getRefundedAmount().add(amount);
        p.setRefundedAmount(total);
        PaymentStatus next = total.compareTo(p.getAmount()) == 0 ? PaymentStatus.REFUNDED : PaymentStatus.PARTIAL_REFUNDED;
        return PaymentResponse.from(lifecycle.apply(p, next, null, null));
    }
}
