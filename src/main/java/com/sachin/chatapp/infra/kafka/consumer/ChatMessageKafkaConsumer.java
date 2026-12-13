package com.sachin.chatapp.infra.kafka.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sachin.chatapp.dto.response.MessageDTO;
import com.sachin.chatapp.dto.response.TypingIndicatorDTO;
import com.sachin.chatapp.infra.kafka.model.KafkaChatMessage;
import com.sachin.chatapp.infra.kafka.producer.ChatMessageProducer;
import com.sachin.chatapp.model.Chat;
import com.sachin.chatapp.model.Message;
import com.sachin.chatapp.model.User;
import com.sachin.chatapp.service.ChatService;
import com.sachin.chatapp.service.MessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;


@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "chat.infra.kafka", name = "enabled", havingValue = "true")
public class ChatMessageKafkaConsumer {

    private final ObjectMapper objectMapper;
    private final MessageService messageService;
    private final ChatService chatService;
    private final ChatMessageProducer producer;
    private final SimpMessagingTemplate messagingTemplate;

    @KafkaListener(topics = "${chat.infra.kafka.topics.messages:chat.messages}",
            groupId = "${spring.kafka.consumer.group-id:chatapp-group}",
            containerFactory = "kafkaListenerContainerFactory")
    @Transactional(readOnly = true)
    public void consumeMessage(String payload, Acknowledgment ack) {
        KafkaChatMessage event;
        try {
            event = objectMapper.readValue(payload, KafkaChatMessage.class);
        } catch (Exception e) {
            log.error("Unparseable Kafka message, routing to DLQ: {}", e.getMessage());
            producer.publishToDlq(payload);
            ack.acknowledge();
            return;
        }

        try {
            Message message = messageService.findMessageById(UUID.fromString(event.getMessageId()));
            MessageDTO dto = MessageDTO.fromMessage(message);

            List<String> recipients = event.getRecipientIds();
            if (recipients == null || recipients.isEmpty()) {
                recipients = message.getChat().getUsers().stream()
                        .map(u -> u.getId().toString()).toList();
            }
            for (String recipientId : recipients) {
                messagingTemplate.convertAndSend("/topic/" + recipientId, dto);
            }
            ack.acknowledge();
        } catch (Exception e) {
            log.error("Failed to broadcast message {}, routing to DLQ: {}",
                    event.getMessageId(), e.getMessage(), e);
            producer.publishToDlq(payload);
            ack.acknowledge(); // message is safe in DB + DLQ; don't block the partition
        }
    }

    @KafkaListener(topics = "${chat.infra.kafka.topics.typing:chat.typing}",
            groupId = "${spring.kafka.consumer.group-id:chatapp-group}",
            containerFactory = "kafkaListenerContainerFactory")
    @Transactional(readOnly = true)
    public void consumeTyping(String payload, Acknowledgment ack) {
        try {
            KafkaChatMessage event = objectMapper.readValue(payload, KafkaChatMessage.class);
            UUID chatId = UUID.fromString(event.getChatId());
            UUID senderId = event.getSenderId() == null ? null : UUID.fromString(event.getSenderId());

            List<String> recipients = event.getRecipientIds();
            if (recipients == null || recipients.isEmpty()) {
                Chat chat = chatService.findChatById(chatId);
                recipients = chat.getUsers().stream().map(User::getId)
                        .filter(id -> !id.equals(senderId)).map(UUID::toString).toList();
            }

            TypingIndicatorDTO dto = TypingIndicatorDTO.builder()
                    .chatId(chatId)
                    .senderId(senderId)
                    .typing(Boolean.TRUE.equals(event.getTyping()))
                    .build();
            for (String recipientId : recipients) {
                if (recipientId.equals(event.getSenderId())) continue;
                messagingTemplate.convertAndSend("/topic/" + recipientId, dto);
            }
            ack.acknowledge();
        } catch (Exception e) {
            log.warn("Typing fan-out failed (dropping, acking): {}", e.getMessage());
            ack.acknowledge(); // typing is ephemeral — never DLQ/retry it
        }
    }
}
