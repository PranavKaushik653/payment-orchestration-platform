package com.payments.system.repository;

import com.payments.system.enums.PaymentStatus;
import com.payments.system.model.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    boolean existsByIdempotencyKey(String idempotencyKey);
    List<Payment> findTop200ByMerchantIdOrderByCreatedAtDesc(String merchantId);
    Optional<Payment> findByIdAndMerchantId(UUID id, String merchantId);
    long countByMerchantId(String merchantId);
    long countByMerchantIdAndStatusIn(String merchantId, Collection<PaymentStatus> statuses);
    long countByMerchantIdAndStatus(String merchantId, PaymentStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") UUID id);

    @Query("select p.currency, sum(p.amount) from Payment p where p.merchantId = :merchantId and p.status in :statuses group by p.currency")
    List<Object[]> volumeByCurrency(@Param("merchantId") String merchantId, @Param("statuses") Collection<PaymentStatus> statuses);
}
