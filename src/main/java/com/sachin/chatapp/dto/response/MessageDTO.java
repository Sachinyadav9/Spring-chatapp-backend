package com.sachin.chatapp.dto.response;

import com.sachin.chatapp.infra.redis.model.UserPresence;
import com.sachin.chatapp.model.Message;
import lombok.Builder;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;

@Builder
public record MessageDTO(UUID id, String content, LocalDateTime timeStamp, UserDTO user, Set<UUID> readBy) {

    public static MessageDTO fromMessage(Message message) {
        return fromMessage(message, null, null);
    }

    public static MessageDTO fromMessage(Message message,
                                         Function<UUID, UserPresence> presenceProvider,
                                         Function<UUID, Instant> lastSeenProvider) {
        if (Objects.isNull(message)) return null;
        UserDTO user = message.getUser() == null ? null
                : UserDTO.fromUser(message.getUser(),
                        presenceProvider == null ? null : presenceProvider.apply(message.getUser().getId()),
                        lastSeenProvider == null ? null : lastSeenProvider.apply(message.getUser().getId()));
        return MessageDTO.builder()
                .id(message.getId())
                .content(message.getContent())
                .timeStamp(message.getTimeStamp())
                .user(user)
                .readBy(message.getReadBy() == null ? Set.of() : new HashSet<>(message.getReadBy()))
                .build();
    }

    public static List<MessageDTO> fromMessages(Collection<Message> messages) {
        return fromMessages(messages, null, null);
    }

    public static List<MessageDTO> fromMessages(Collection<Message> messages,
                                                Function<UUID, UserPresence> presenceProvider,
                                                Function<UUID, Instant> lastSeenProvider) {
        if (Objects.isNull(messages)) return List.of();
        return messages.stream()
                .map(m -> fromMessage(m, presenceProvider, lastSeenProvider))
                .toList();
    }

}
