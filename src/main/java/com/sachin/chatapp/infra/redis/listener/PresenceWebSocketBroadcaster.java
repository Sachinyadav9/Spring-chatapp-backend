package com.sachin.chatapp.infra.redis.listener;

import com.sachin.chatapp.dto.response.PresenceDTO;
import com.sachin.chatapp.service.PresenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;


@Slf4j
@Component
@RequiredArgsConstructor
public class PresenceWebSocketBroadcaster {

    private final SimpMessagingTemplate messagingTemplate;
    private final PresenceService presenceService;

    @EventListener
    public void onStatusChanged(UserStatusChangedEvent event) {
        try {
            UUID id = UUID.fromString(event.getUserId());
            PresenceDTO dto = PresenceDTO.from(id, event.getPresence(),
                    presenceService.getLastSeenAt(id).orElse(
                            event.getPresence() == null ? null : event.getPresence().getLastSeenAt()));
            messagingTemplate.convertAndSend("/topic/presence", dto);
            log.debug("Broadcast presence {} -> {}", event.getUserId(), event.getStatus());
        } catch (Exception e) {
            log.warn("Presence broadcast failed for user {}: {}", event.getUserId(), e.getMessage());
        }
    }
}
