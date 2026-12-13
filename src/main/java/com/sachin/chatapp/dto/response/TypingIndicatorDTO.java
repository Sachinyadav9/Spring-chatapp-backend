package com.sachin.chatapp.dto.response;

import lombok.Builder;

import java.util.UUID;

/** Payload broadcast to /topic/{userId} when someone types (or stops) in a chat. */
@Builder
public record TypingIndicatorDTO(UUID chatId, UUID senderId, boolean typing) {
}
