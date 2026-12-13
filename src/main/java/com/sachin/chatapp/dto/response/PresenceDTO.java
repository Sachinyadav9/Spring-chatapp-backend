package com.sachin.chatapp.dto.response;

import com.sachin.chatapp.infra.redis.model.UserPresence;
import com.sachin.chatapp.infra.redis.model.UserStatus;
import lombok.Builder;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

@Builder
public record PresenceDTO(UUID userId,
                          String status,
                          Boolean online,
                          LocalDateTime lastSeenAt,
                          String platform,
                          String deviceInfo,
                          String currentSessionId) {

    /** Builds a DTO even for offline users (last-seen kept separately in Redis). */
    public static PresenceDTO from(UUID userId, UserPresence presence, Instant lastSeenAt) {
        Instant seen = lastSeenAt != null ? lastSeenAt
                : (presence == null ? null : presence.getLastSeenAt());
        UserStatus status = presence == null || presence.getStatus() == null
                ? UserStatus.OFFLINE : presence.getStatus();
        return PresenceDTO.builder()
                .userId(userId)
                .status(status.name())
                .online(status == UserStatus.ONLINE)
                .lastSeenAt(seen == null ? null : LocalDateTime.ofInstant(seen, ZoneId.systemDefault()))
                .platform(presence == null ? null : presence.getPlatform())
                .deviceInfo(presence == null ? null : presence.getDeviceInfo())
                .currentSessionId(presence == null ? null : presence.getCurrentSessionId())
                .build();
    }

    public static PresenceDTO from(UUID userId, Optional<UserPresence> presence, Optional<Instant> lastSeenAt) {
        return from(userId, presence.orElse(null), lastSeenAt.orElse(null));
    }
}
