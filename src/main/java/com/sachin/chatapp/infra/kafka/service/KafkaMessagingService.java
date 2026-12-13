package com.sachin.chatapp.infra.kafka.service;

import com.sachin.chatapp.infra.kafka.model.KafkaChatMessage;
import com.sachin.chatapp.infra.kafka.producer.ChatMessageProducer;
import com.sachin.chatapp.model.Message;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;


@Service
@RequiredArgsConstructor
public class KafkaMessagingService {

    private final ChatMessageProducer producer;

    public boolean isEnabled() {
        return producer.isEnabled();
    }

    public KafkaChatMessage toMessageEvent(Message message) {
        List<String> recipientIds = message.getChat() == null || message.getChat().getUsers() == null
                ? List.of()
                : message.getChat().getUsers().stream()
                        .map(u -> u.getId().toString())
                        .collect(Collectors.toList());

        return KafkaChatMessage.builder()
                .eventType(KafkaChatMessage.EventType.MESSAGE_SENT.name())
                .messageId(message.getId() == null ? null : message.getId().toString())
                .chatId(message.getChat() == null || message.getChat().getId() == null
                        ? null : message.getChat().getId().toString())
                .senderId(message.getUser() == null || message.getUser().getId() == null
                        ? null : message.getUser().getId().toString())
                .content(message.getContent())
                .timestamp(message.getTimeStamp() == null ? null : message.getTimeStamp().toString())
                .recipientIds(recipientIds)
                .build();
    }

    public void publishMessage(KafkaChatMessage event) {
        producer.publishMessage(event);
    }

    public void publishMessage(Message savedMessage) {
        producer.publishMessage(toMessageEvent(savedMessage));
    }

    public void publishTyping(UUID chatId, UUID senderId, boolean typing, List<UUID> recipientIds) {
        producer.publishTyping(KafkaChatMessage.builder()
                .eventType(KafkaChatMessage.EventType.TYPING.name())
                .chatId(chatId == null ? null : chatId.toString())
                .senderId(senderId == null ? null : senderId.toString())
                .typing(typing)
                .recipientIds(recipientIds == null ? List.of()
                        : recipientIds.stream().map(UUID::toString).collect(Collectors.toList()))
                .build());
    }
}
