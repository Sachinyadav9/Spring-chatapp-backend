package com.sachin.chatapp.dto.request;

import java.util.UUID;

/** STOMP payload for /app/typing — recipient fan-out is resolved server-side. */
public record TypingRequestDTO(UUID chatId, UUID senderId, boolean typing) {
}
