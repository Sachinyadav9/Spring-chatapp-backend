package com.sachin.chatapp.dto.response;

import com.sachin.chatapp.infra.redis.model.UserPresence;
import com.sachin.chatapp.model.Chat;
import lombok.Builder;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;

@Builder
public record ChatDTO(
        UUID id,
        String chatName,
        Boolean isGroup,
        Set<UserDTO> admins,
        Set<UserDTO> users,
        UserDTO createdBy,
        List<MessageDTO> messages) {

    public static ChatDTO fromChat(Chat chat) {
        return fromChat(chat, null, null);
    }

    public static ChatDTO fromChat(Chat chat,
                                   Function<UUID, UserPresence> presenceProvider,
                                   Function<UUID, Instant> lastSeenProvider) {
        if (Objects.isNull(chat)) return null;
        return ChatDTO.builder()
                .id(chat.getId())
                .chatName(chat.getChatName())
                .isGroup(chat.getIsGroup())
                .admins(UserDTO.fromUsers(chat.getAdmins(), presenceProvider, lastSeenProvider))
                .users(UserDTO.fromUsers(chat.getUsers(), presenceProvider, lastSeenProvider))
                .createdBy(UserDTO.fromUser(chat.getCreatedBy(),
                        presenceProvider == null || chat.getCreatedBy() == null ? null
                                : presenceProvider.apply(chat.getCreatedBy().getId()),
                        lastSeenProvider == null || chat.getCreatedBy() == null ? null
                                : lastSeenProvider.apply(chat.getCreatedBy().getId())))
                .messages(MessageDTO.fromMessages(chat.getMessages(), presenceProvider, lastSeenProvider))
                .build();
    }

    public static List<ChatDTO> fromChats(Collection<Chat> chats) {
        return fromChats(chats, null, null);
    }

    public static List<ChatDTO> fromChats(Collection<Chat> chats,
                                          Function<UUID, UserPresence> presenceProvider,
                                          Function<UUID, Instant> lastSeenProvider) {
        if (Objects.isNull(chats)) return List.of();
        return chats.stream()
                .map(c -> fromChat(c, presenceProvider, lastSeenProvider))
                .toList();
    }

}
