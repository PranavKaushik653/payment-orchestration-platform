package com.payments.system.repository;

import com.payments.system.model.ConsoleUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ConsoleUserRepository extends JpaRepository<ConsoleUser, UUID> {
    Optional<ConsoleUser> findByUsername(String username);
    boolean existsByUsername(String username);
}
