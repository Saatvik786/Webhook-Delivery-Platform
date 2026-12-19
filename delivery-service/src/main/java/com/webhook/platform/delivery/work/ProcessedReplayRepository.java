package com.webhook.platform.delivery.work;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedReplayRepository extends JpaRepository<ProcessedReplay, UUID> {
}
