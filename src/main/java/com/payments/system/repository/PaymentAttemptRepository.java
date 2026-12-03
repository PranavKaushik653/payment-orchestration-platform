package com.payments.system.repository;

import com.payments.system.model.PaymentAttempt;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, UUID> {
    List<PaymentAttempt> findByPayment_IdOrderByAttemptNumberAsc(UUID paymentId);
    long countByPayment_Id(UUID paymentId);

    @Query("select count(a) from PaymentAttempt a where a.payment.merchantId = :merchantId and a.fallbackReason is not null")
    long countFailovers(@Param("merchantId") String merchantId);

    @Query("select a.providerName, count(a) from PaymentAttempt a where a.payment.merchantId = :merchantId group by a.providerName")
    List<Object[]> countByProvider(@Param("merchantId") String merchantId);

    @Query("select a.providerName, count(a), sum(case when a.status = com.payments.system.enums.AttemptStatus.SUCCEEDED then 1 else 0 end), avg(a.latencyMs) from PaymentAttempt a where a.payment.merchantId = :merchantId group by a.providerName")
    List<Object[]> statsByProvider(@Param("merchantId") String merchantId);

    @Query("select a.latencyMs from PaymentAttempt a where a.payment.merchantId = :merchantId order by a.createdAt desc")
    List<Long> recentLatencies(@Param("merchantId") String merchantId, Pageable pageable);
}
