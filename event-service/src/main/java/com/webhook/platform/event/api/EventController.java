package com.webhook.platform.event.api;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.webhook.platform.event.api.dto.EventDetailResponse;
import com.webhook.platform.event.api.dto.EventPublishResult;
import com.webhook.platform.event.api.dto.EventResponse;
import com.webhook.platform.event.api.dto.PageResponse;
import com.webhook.platform.event.api.dto.PublishEventRequest;
import com.webhook.platform.event.api.dto.ReplayEventRequest;
import com.webhook.platform.event.api.dto.ReplayResponse;
import com.webhook.platform.event.ingest.EventPublishService;
import com.webhook.platform.event.ingest.EventReplayService;

@RestController
@RequestMapping("/api/v1/events")
public class EventController {

    private final EventPublishService eventPublishService;
    private final EventReplayService eventReplayService;

    public EventController(EventPublishService eventPublishService, EventReplayService eventReplayService) {
        this.eventPublishService = eventPublishService;
        this.eventReplayService = eventReplayService;
    }

    @PostMapping
    public ResponseEntity<EventResponse> publish(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PublishEventRequest request) {
        EventPublishResult result = eventPublishService.publish(idempotencyKey, request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.body());
    }

    @GetMapping
    public PageResponse<EventResponse> list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return eventPublishService.list(page, size);
    }

    @GetMapping("/{id}")
    public EventDetailResponse get(@PathVariable UUID id) {
        return eventPublishService.get(id);
    }

    @PostMapping("/{id}/replay")
    public ResponseEntity<ReplayResponse> replay(
            @PathVariable UUID id,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody(required = false) ReplayEventRequest request) {
        ReplayResponse body = eventReplayService.replay(id, idempotencyKey, request);
        return ResponseEntity.accepted().body(body);
    }
}
