package com.payments.system.service;

import com.payments.system.config.SandboxProperties;
import com.payments.system.enums.PaymentStatus;
import com.payments.system.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Resolves sandbox "pending@upi" payments after 3-5s using Spring's TaskScheduler. */
@Component
@RequiredArgsConstructor
@Slf4j
public class PendingPaymentResolver {

    private final TaskScheduler taskScheduler;
    private final PaymentRepository paymentRepository;
    private final PaymentLifecycle lifecycle;
    private final SandboxProperties props;

    public void schedule(UUID paymentId) {
        long delay = ThreadLocalRandom.current().nextLong(props.getPendingMinMs(), props.getPendingMaxMs() + 1);
        taskScheduler.schedule(() -> resolve(paymentId), Instant.now().plusMillis(delay));
        log.info("Payment {} will resolve in {} ms", paymentId, delay);
    }

    void resolve(UUID paymentId) {
        try {
            paymentRepository.findById(paymentId)
                    .filter(p -> p.getStatus() == PaymentStatus.PROCESSING)
                    .ifPresent(p -> lifecycle.apply(p, PaymentStatus.SUCCEEDED, null, null));
        } catch (Exception e) {
            log.error("Failed to resolve pending payment {}", paymentId, e);
        }
    }
}
