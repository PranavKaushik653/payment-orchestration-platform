package com.payments.system.repository;

import com.payments.system.model.Merchant;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface MerchantRepository extends JpaRepository<Merchant, String> {
    Optional<Merchant> findBySecretKeyHash(String secretKeyHash);
}