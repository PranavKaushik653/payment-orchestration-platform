package com.payments.system.repository;

import com.payments.system.model.WebhookDelivery;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WebhookDeliveryRepository extends JpaRepository<WebhookDelivery, UUID> {
    Optional<WebhookDelivery> findByEventId(String eventId);
    List<WebhookDelivery> findByPaymentIdOrderByCreatedAtAsc(UUID paymentId);
    List<WebhookDelivery> findTop100ByMerchantIdOrderByCreatedAtDesc(String merchantId);
    Optional<WebhookDelivery> findByIdAndMerchantId(UUID id, String merchantId);
}
