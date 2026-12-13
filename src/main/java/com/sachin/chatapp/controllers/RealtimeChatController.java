package com.sachin.chatapp.controllers;

import com.sachin.chatapp.dto.request.SendMessageRequestDTO;
import com.sachin.chatapp.dto.request.TypingRequestDTO;
import com.sachin.chatapp.dto.response.TypingIndicatorDTO;
import com.sachin.chatapp.infra.kafka.service.KafkaMessagingService;
import com.sachin.chatapp.model.Message;
import com.sachin.chatapp.model.User;
import com.sachin.chatapp.service.ChatService;
import com.sachin.chatapp.service.MessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.List;
import java.util.Objects;
import java.util.UUID;


@Slf4j
@Controller
@RequiredArgsConstructor
public class RealtimeChatController {

    private final SimpMessagingTemplate messagingTemplate;
    private final MessageService messageService;
    private final ChatService chatService;
    private final KafkaMessagingService kafkaMessagingService;

    @MessageMapping("/messages")
    public void receiveMessage(@Payload Message message) {
        UUID chatId = message.getChat() == null ? null : message.getChat().getId();
        UUID senderId = message.getUser() == null ? null : message.getUser().getId();

        if (chatId != null && senderId != null && message.getContent() != null) {
            try {
                messageService.sendMessage(
                        new SendMessageRequestDTO(chatId, message.getContent()), senderId);
                if (!kafkaMessagingService.isEnabled()) {
                    broadcastPayload(message); // Kafka consumer does this when enabled
                }
                return;
            } catch (Exception e) {
                log.warn("WebSocket message persist failed, falling back to direct broadcast: {}", e.getMessage());
            }
        }
        broadcastPayload(message);
    }

    @MessageMapping("/typing")
    public void receiveTyping(@Payload TypingRequestDTO req) {
        if (req == null || req.chatId() == null || req.senderId() == null) {
            return;
        }
        List<UUID> recipientIds = List.of();
        try {
            recipientIds = chatService.findChatById(req.chatId()).getUsers().stream()
                    .map(User::getId)
                    .filter(id -> !id.equals(req.senderId()))
                    .toList();
        } catch (Exception e) {
            log.debug("Typing recipient lookup failed for chat {}: {}", req.chatId(), e.getMessage());
        }

        kafkaMessagingService.publishTyping(req.chatId(), req.senderId(), req.typing(), recipientIds);

        if (!kafkaMessagingService.isEnabled()) {
            TypingIndicatorDTO dto = TypingIndicatorDTO.builder()
                    .chatId(req.chatId()).senderId(req.senderId()).typing(req.typing()).build();
            for (UUID recipientId : recipientIds) {
                messagingTemplate.convertAndSend("/topic/" + recipientId, dto);
            }
        }
    }


    private void broadcastPayload(Message message) {
        if (message == null || message.getChat() == null || message.getChat().getUsers() == null) {
            return;
        }
        for (User user : message.getChat().getUsers()) {
            if (!Objects.isNull(user)) {
                messagingTemplate.convertAndSend("/topic/" + user.getId(), message);
            }
        }
    }

}
