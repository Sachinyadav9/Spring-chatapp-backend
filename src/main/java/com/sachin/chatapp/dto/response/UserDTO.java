package com.sachin.chatapp.dto.response;

import com.sachin.chatapp.infra.redis.model.UserPresence;
import com.sachin.chatapp.infra.redis.model.UserStatus;
import com.sachin.chatapp.model.User;
import lombok.Builder;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * online/status/lastSeenAt are Redis-presence fields.
 * The original fromUser/fromUsers factories (used by tests and non-presence
 * code paths) default to OFFLINE with no last-seen — identical responses
 * to before when Redis is disabled.
 * INVISIBLE is always exposed to other users as OFFLINE (privacy).
 */
@Builder
public record UserDTO(UUID id, String email, String fullName,
                      Boolean online, String status, LocalDateTime lastSeenAt) {

    public static UserDTO fromUser(User user) {
        return fromUser(user, null, null);
    }

    public static UserDTO fromUser(User user, UserPresence presence) {
        return fromUser(user, presence, presence == null ? null : presence.getLastSeenAt());
    }

    public static UserDTO fromUser(User user, UserPresence presence, Instant lastSeenAt) {
        if (Objects.isNull(user)) return null;

        boolean online = false;
        String status = UserStatus.OFFLINE.name();
        Instant seen = lastSeenAt;

        if (presence != null && presence.getStatus() != null) {
            if (presence.getStatus() == UserStatus.INVISIBLE) {
                status = UserStatus.OFFLINE.name(); // privacy: never leak INVISIBLE
            } else {
                status = presence.getStatus().name();
                online = presence.getStatus() == UserStatus.ONLINE;
            }
            if (seen == null) {
                seen = presence.getLastSeenAt();
            }
        }

        return UserDTO.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .online(online)
                .status(status)
                .lastSeenAt(seen == null ? null : LocalDateTime.ofInstant(seen, ZoneId.systemDefault()))
                .build();
    }

    public static Set<UserDTO> fromUsers(Collection<User> users) {
        return fromUsers(users, null, null);
    }

    public static Set<UserDTO> fromUsers(Collection<User> users,
                                         Function<UUID, UserPresence> presenceProvider,
                                         Function<UUID, Instant> lastSeenProvider) {
        if (Objects.isNull(users)) return Set.of();
        return users.stream()
                .map(u -> fromUser(u,
                        presenceProvider == null ? null : presenceProvider.apply(u.getId()),
                        lastSeenProvider == null ? null : lastSeenProvider.apply(u.getId())))
                .collect(Collectors.toSet());
    }

    public static List<UserDTO> fromUsersAsList(Collection<User> users) {
        return fromUsersAsList(users, null, null);
    }

    public static List<UserDTO> fromUsersAsList(Collection<User> users,
                                                Function<UUID, UserPresence> presenceProvider,
                                                Function<UUID, Instant> lastSeenProvider) {
        if (Objects.isNull(users)) return List.of();
        return users.stream()
                .map(u -> fromUser(u,
                        presenceProvider == null ? null : presenceProvider.apply(u.getId()),
                        lastSeenProvider == null ? null : lastSeenProvider.apply(u.getId())))
                .toList();
    }

}
