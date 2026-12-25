package com.awp.application;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ApplicationRepository extends JpaRepository<PlatformApplication, String> {
    Optional<PlatformApplication> findByIdempotencyKey(String idempotencyKey);
}
