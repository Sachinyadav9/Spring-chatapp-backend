package com.sachin.chatapp.service.implementation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sachin.chatapp.infra.redis.listener.UserStatusChangedEvent;
import com.sachin.chatapp.infra.redis.model.UserPresence;
import com.sachin.chatapp.infra.redis.model.UserStatus;
import com.sachin.chatapp.infra.redis.util.RedisKeyUtils;
import com.sachin.chatapp.service.PresenceService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;


@Slf4j
@Service
public class PresenceServiceImpl implements PresenceService {

    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final boolean enabled;
    private final int defaultTtlSeconds;

    public PresenceServiceImpl(ObjectProvider<StringRedisTemplate> redisProvider,
                               ObjectMapper objectMapper,
                               ApplicationEventPublisher eventPublisher,
                               @Value("${chat.infra.redis.enabled:false}") boolean enabled,
                               @Value("${chat.infra.redis.default-ttl-seconds:300}") int defaultTtlSeconds) {
        this.redisProvider = redisProvider;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
        this.enabled = enabled;
        this.defaultTtlSeconds = defaultTtlSeconds > 0 ? defaultTtlSeconds : DEFAULT_TTL_SECONDS;
    }

    private StringRedisTemplate redis() {
        if (!enabled) {
            return null;
        }
        try {
            return redisProvider.getIfAvailable();
        } catch (Exception e) {
            log.warn("Redis unavailable, presence degraded: {}", e.getMessage());
            return null;
        }
    }

    @Override
    public boolean isEnabled() {
        return enabled && redis() != null;
    }

    /* ------------------------------------------------------------------ */
    /* Lifecycle                                                          */
    /* ------------------------------------------------------------------ */

    @Override
    public void setOnline(UUID userId, String sessionId, String platform, String deviceInfo) {
        setOnline(userId, sessionId, platform, deviceInfo, defaultTtlSeconds);
    }

    @Override
    public void setOnline(UUID userId, String sessionId, String platform, String deviceInfo, int ttlSeconds) {
        StringRedisTemplate redis = redis();
        if (redis == null || userId == null) return;
        try {
            String id = userId.toString();
            Duration ttl = Duration.ofSeconds(ttlSeconds > 0 ? ttlSeconds : defaultTtlSeconds);
            Instant now = Instant.now();

            redis.opsForValue().set(RedisKeyUtils.userStatusKey(id), UserStatus.ONLINE.name(), ttl);

            UserPresence presence = UserPresence.builder()
                    .userId(id)
                    .status(UserStatus.ONLINE)
                    .lastSeenAt(now)
                    .platform(platform)
                    .deviceInfo(deviceInfo)
                    .currentSessionId(sessionId)
                    .build();
            redis.opsForValue().set(RedisKeyUtils.userPresenceKey(id),
                    objectMapper.writeValueAsString(presence), ttl);

            // last-seen: NO TTL on purpose (survives offline, shown as "last seen ...")
            redis.opsForValue().set(RedisKeyUtils.userLastSeenKey(id), String.valueOf(now.toEpochMilli()));

            if (sessionId != null) {
                redis.opsForSet().add(RedisKeyUtils.userSessionsKey(id), sessionId);
                redis.expire(RedisKeyUtils.userSessionsKey(id), ttl);
            }
            redis.opsForSet().add(RedisKeyUtils.ONLINE_USERS_SET, id);

            eventPublisher.publishEvent(new UserStatusChangedEvent(this, id, UserStatus.ONLINE, presence));
        } catch (Exception e) {
            log.warn("setOnline failed for user {} (degraded): {}", userId, e.getMessage());
        }
    }

    @Override
    public void setOffline(UUID userId, String sessionId) {
        StringRedisTemplate redis = redis();
        if (redis == null || userId == null) return;
        try {
            String id = userId.toString();
            if (sessionId != null) {
                redis.opsForSet().remove(RedisKeyUtils.userSessionsKey(id), sessionId);
            }
            Long remaining = sessionId == null ? 0L
                    : redis.opsForSet().size(RedisKeyUtils.userSessionsKey(id));
            if (remaining == null || remaining == 0) {
                redis.delete(RedisKeyUtils.userStatusKey(id));
                redis.delete(RedisKeyUtils.userPresenceKey(id));
                redis.opsForSet().remove(RedisKeyUtils.ONLINE_USERS_SET, id);
                Instant now = Instant.now();
                redis.opsForValue().set(RedisKeyUtils.userLastSeenKey(id), String.valueOf(now.toEpochMilli()));

                UserPresence presence = UserPresence.builder()
                        .userId(id).status(UserStatus.OFFLINE).lastSeenAt(now).build();
                eventPublisher.publishEvent(new UserStatusChangedEvent(this, id, UserStatus.OFFLINE, presence));
            }
        } catch (Exception e) {
            log.warn("setOffline failed for user {} (degraded): {}", userId, e.getMessage());
        }
    }

    @Override
    public void heartbeat(UUID userId) {
        heartbeat(userId, defaultTtlSeconds);
    }

    @Override
    public void heartbeat(UUID userId, int ttlSeconds) {
        StringRedisTemplate redis = redis();
        if (redis == null || userId == null) return;
        try {
            String id = userId.toString();
            if (redis.opsForValue().get(RedisKeyUtils.userStatusKey(id)) == null) {
                return; // already expired/offline — heartbeat never resurrects a user
            }
            Duration ttl = Duration.ofSeconds(ttlSeconds > 0 ? ttlSeconds : defaultTtlSeconds);
            redis.expire(RedisKeyUtils.userStatusKey(id), ttl);
            redis.expire(RedisKeyUtils.userPresenceKey(id), ttl);
            redis.expire(RedisKeyUtils.userSessionsKey(id), ttl);
            redis.opsForValue().set(RedisKeyUtils.userLastSeenKey(id),
                    String.valueOf(Instant.now().toEpochMilli()));
        } catch (Exception e) {
            log.warn("heartbeat failed for user {} (degraded): {}", userId, e.getMessage());
        }
    }


    @Override
    public UserStatus getStatus(UUID userId) {
        StringRedisTemplate redis = redis();
        if (redis == null || userId == null) return UserStatus.OFFLINE;
        try {
            String status = redis.opsForValue().get(RedisKeyUtils.userStatusKey(userId.toString()));
            return status == null ? UserStatus.OFFLINE : UserStatus.valueOf(status.toUpperCase());
        } catch (Exception e) {
            return UserStatus.OFFLINE;
        }
    }

    @Override
    public boolean isOnline(UUID userId) {
        return getStatus(userId) == UserStatus.ONLINE;
    }

    @Override
    public Optional<UserPresence> getPresence(UUID userId) {
        StringRedisTemplate redis = redis();
        if (redis == null || userId == null) return Optional.empty();
        try {
            String json = redis.opsForValue().get(RedisKeyUtils.userPresenceKey(userId.toString()));
            if (json == null) return Optional.empty();
            return Optional.ofNullable(objectMapper.readValue(json, UserPresence.class));
        } catch (Exception e) {
            log.warn("getPresence failed for user {}: {}", userId, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public UserPresence getPresenceOrNull(UUID userId) {
        return getPresence(userId).orElse(null);
    }

    @Override
    public Optional<Instant> getLastSeenAt(UUID userId) {
        StringRedisTemplate redis = redis();
        if (redis == null || userId == null) return Optional.empty();
        try {
            String v = redis.opsForValue().get(RedisKeyUtils.userLastSeenKey(userId.toString()));
            return v == null ? Optional.empty() : Optional.of(Instant.ofEpochMilli(Long.parseLong(v)));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    @Override
    public Set<UUID> getOnlineUsers() {
        StringRedisTemplate redis = redis();
        if (redis == null) return Collections.emptySet();
        try {
            Set<String> members = redis.opsForSet().members(RedisKeyUtils.ONLINE_USERS_SET);
            if (members == null) return Collections.emptySet();
            Set<UUID> out = new LinkedHashSet<>();
            for (String m : members) {
                try { out.add(UUID.fromString(m)); } catch (IllegalArgumentException ignored) { }
            }
            return out;
        } catch (Exception e) {
            return Collections.emptySet();
        }
    }

    @Override
    public long getOnlineUserCount() {
        StringRedisTemplate redis = redis();
        if (redis == null) return 0L;
        try {
            Long n = redis.opsForSet().size(RedisKeyUtils.ONLINE_USERS_SET);
            return n == null ? 0L : n;
        } catch (Exception e) {
            return 0L;
        }
    }

 
    @Override
    public void setStatus(UUID userId, UserStatus status) {
        StringRedisTemplate redis = redis();
        if (redis == null || userId == null || status == null) return;
        try {
            String id = userId.toString();
            if (!isOnline(userId) && getStatus(userId) == UserStatus.OFFLINE) {
                return; // cannot set AWAY/BUSY for a user who is not present
            }
            Long remainingTtl = redis.getExpire(RedisKeyUtils.userStatusKey(id));
            Duration ttl = (remainingTtl == null || remainingTtl <= 0)
                    ? Duration.ofSeconds(defaultTtlSeconds) : Duration.ofSeconds(remainingTtl);

            redis.opsForValue().set(RedisKeyUtils.userStatusKey(id), status.name(), ttl);

            UserPresence presence = getPresence(userId).orElseGet(() -> UserPresence.builder()
                    .userId(id).platform("web").build());
            presence.setStatus(status);
            presence.setLastSeenAt(Instant.now());
            redis.opsForValue().set(RedisKeyUtils.userPresenceKey(id),
                    objectMapper.writeValueAsString(presence), ttl);

            if (status == UserStatus.ONLINE) {
                redis.opsForSet().add(RedisKeyUtils.ONLINE_USERS_SET, id);
            }
            eventPublisher.publishEvent(new UserStatusChangedEvent(this, id, status, presence));
        } catch (Exception e) {
            log.warn("setStatus failed for user {} (degraded): {}", userId, e.getMessage());
        }
    }

    @Override
    public void handlePresenceExpired(UUID userId) {
        StringRedisTemplate redis = redis();
        if (redis == null || userId == null) return;
        try {
            String id = userId.toString();
            redis.delete(RedisKeyUtils.userStatusKey(id));
            redis.delete(RedisKeyUtils.userPresenceKey(id));
            redis.delete(RedisKeyUtils.userSessionsKey(id));
            redis.opsForSet().remove(RedisKeyUtils.ONLINE_USERS_SET, id);
            // NOTE: last-seen intentionally kept (no TTL).
            UserPresence presence = UserPresence.builder()
                    .userId(id).status(UserStatus.OFFLINE)
                    .lastSeenAt(getLastSeenAt(userId).orElse(null)).build();
            eventPublisher.publishEvent(new UserStatusChangedEvent(this, id, UserStatus.OFFLINE, presence));
            log.info("Presence expired for user {}", userId);
        } catch (Exception e) {
            log.warn("handlePresenceExpired failed for user {}: {}", userId, e.getMessage());
        }
    }

    @Override
    public void removeUserCompletely(UUID userId) {
        StringRedisTemplate redis = redis();
        if (redis == null || userId == null) return;
        try {
            String id = userId.toString();
            redis.delete(RedisKeyUtils.userStatusKey(id));
            redis.delete(RedisKeyUtils.userPresenceKey(id));
            redis.delete(RedisKeyUtils.userLastSeenKey(id));
            redis.delete(RedisKeyUtils.userSessionsKey(id));
            redis.opsForSet().remove(RedisKeyUtils.ONLINE_USERS_SET, id);
        } catch (Exception e) {
            log.warn("removeUserCompletely failed for user {}: {}", userId, e.getMessage());
        }
    }
}
