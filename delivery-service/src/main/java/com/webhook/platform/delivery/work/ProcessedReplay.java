package com.webhook.platform.delivery.work;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "processed_replays")
public class ProcessedReplay {

    @Id
    @Column(name = "replay_id", nullable = false)
    private UUID replayId;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    protected ProcessedReplay() {
    }

    public ProcessedReplay(UUID replayId, Instant processedAt) {
        this.replayId = replayId;
        this.processedAt = processedAt;
    }

    public UUID getReplayId() {
        return replayId;
    }
}
