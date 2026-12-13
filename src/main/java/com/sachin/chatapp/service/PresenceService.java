package com.sachin.chatapp.service;

import com.sachin.chatapp.infra.redis.model.UserPresence;
import com.sachin.chatapp.infra.redis.model.UserStatus;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;


public interface PresenceService {

    int DEFAULT_TTL_SECONDS = 300;

    boolean isEnabled();

    /** Mark online (login / STOMP CONNECT). Refreshes all TTL keys. */
    void setOnline(UUID userId, String sessionId, String platform, String deviceInfo);

    void setOnline(UUID userId, String sessionId, String platform, String deviceInfo, int ttlSeconds);

    /** Remove one session; user goes OFFLINE only when no sessions remain. */
    void setOffline(UUID userId, String sessionId);

    /** Refresh TTLs — call periodically (e.g. every 60s) while the client is alive. */
    void heartbeat(UUID userId);

    void heartbeat(UUID userId, int ttlSeconds);

    /** AWAY / BUSY / INVISIBLE / ONLINE. Preserves the remaining TTL. */
    void setStatus(UUID userId, UserStatus status);

    UserStatus getStatus(UUID userId);

    boolean isOnline(UUID userId);

    Optional<UserPresence> getPresence(UUID userId);

    /** Convenience for DTO mapping: null when offline/absent/disabled. */
    UserPresence getPresenceOrNull(UUID userId);

    /** Last seen is stored without TTL; empty when never seen / disabled. */
    Optional<Instant> getLastSeenAt(UUID userId);

    /** All user ids currently in the online set (includes INVISIBLE internally). */
    Set<UUID> getOnlineUsers();

    long getOnlineUserCount();

    /** TTL-expiry cleanup: drops presence, keeps last-seen, publishes OFFLINE. */
    void handlePresenceExpired(UUID userId);

    /** Logout-everywhere / account deletion: drops everything incl. last-seen. */
    void removeUserCompletely(UUID userId);
}
