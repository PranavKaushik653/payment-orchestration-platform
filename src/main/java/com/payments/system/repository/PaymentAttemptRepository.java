package com.payments.system.repository;

import com.payments.system.model.PaymentAttempt;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, UUID> {
    List<PaymentAttempt> findByPayment_IdOrderByAttemptNumberAsc(UUID paymentId);
    long countByPayment_Id(UUID paymentId);
    long countByFallbackReasonIsNotNull();

    @Query("select a.providerName, count(a) from PaymentAttempt a group by a.providerName")
    List<Object[]> countByProvider();

    @Query("select a.latencyMs from PaymentAttempt a order by a.createdAt desc")
    List<Long> recentLatencies(Pageable pageable);
}
