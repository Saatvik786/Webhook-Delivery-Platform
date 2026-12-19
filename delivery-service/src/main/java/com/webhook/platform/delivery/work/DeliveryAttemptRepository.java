package com.webhook.platform.delivery.work;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeliveryAttemptRepository extends JpaRepository<DeliveryAttempt, UUID> {

    boolean existsByDeliveryIdAndReplayGenerationAndAttemptNo(UUID deliveryId, int replayGeneration, int attemptNo);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update DeliveryAttempt a
            set a.status = :status,
                a.httpStatus = :httpStatus,
                a.latencyMs = :latencyMs,
                a.errorCode = :errorCode,
                a.errorMessageSanitized = :message,
                a.finishedAt = :finishedAt
            where a.id = :id
              and a.workerId = :workerId
              and a.leaseToken = :leaseToken
              and a.status = com.webhook.platform.delivery.work.AttemptStatus.STARTED
            """)
    int casFinish(
            @Param("id") UUID id,
            @Param("workerId") UUID workerId,
            @Param("leaseToken") UUID leaseToken,
            @Param("status") AttemptStatus status,
            @Param("httpStatus") Integer httpStatus,
            @Param("latencyMs") Integer latencyMs,
            @Param("errorCode") String errorCode,
            @Param("message") String message,
            @Param("finishedAt") Instant finishedAt);

    @Query("""
            select a from DeliveryAttempt a
            where a.status = com.webhook.platform.delivery.work.AttemptStatus.STARTED
              and a.leaseExpiresAt < :now
            """)
    List<DeliveryAttempt> findExpiredStarted(@Param("now") Instant now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update DeliveryAttempt a
            set a.status = com.webhook.platform.delivery.work.AttemptStatus.FAILED,
                a.errorCode = :errorCode,
                a.finishedAt = :now
            where a.id = :id
              and a.status = com.webhook.platform.delivery.work.AttemptStatus.STARTED
              and a.leaseExpiresAt < :now
            """)
    int expireLease(@Param("id") UUID id, @Param("errorCode") String errorCode, @Param("now") Instant now);
}
