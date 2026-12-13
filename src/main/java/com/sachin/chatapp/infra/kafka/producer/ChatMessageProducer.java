package com.sachin.chatapp.infra.kafka.producer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sachin.chatapp.infra.kafka.model.KafkaChatMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;


@Slf4j
@Component
public class ChatMessageProducer {

    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final ObjectMapper objectMapper;
    private final boolean enabled;
    private final String messagesTopic;
    private final String typingTopic;
    private final String dlqTopic;

    public ChatMessageProducer(ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
                               ObjectMapper objectMapper,
                               @Value("${chat.infra.kafka.enabled:false}") boolean enabled,
                               @Value("${chat.infra.kafka.topics.messages:chat.messages}") String messagesTopic,
                               @Value("${chat.infra.kafka.topics.typing:chat.typing}") String typingTopic,
                               @Value("${chat.infra.kafka.topics.dlq:chat.messages.dlq}") String dlqTopic) {
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.messagesTopic = messagesTopic;
        this.typingTopic = typingTopic;
        this.dlqTopic = dlqTopic;
    }

    public boolean isEnabled() {
        return enabled && kafkaTemplateProvider.getIfAvailable() != null;
    }

    public CompletableFuture<Void> publishMessage(KafkaChatMessage event) {
        return send(messagesTopic, event);
    }

    public CompletableFuture<Void> publishTyping(KafkaChatMessage event) {
        return send(typingTopic, event);
    }

    /** Poison-pill / undeliverable event (raw payload kept as-is). */
    public CompletableFuture<Void> publishToDlq(String rawPayload) {
        KafkaTemplate<String, String> template = templateOrNull();
        if (template == null) {
            return CompletableFuture.completedFuture(null);
        }
        try {
            return template.send(dlqTopic, rawPayload).handle((res, ex) -> {
                if (ex != null) {
                    log.warn("DLQ publish failed (topic {}): {}", dlqTopic, ex.getMessage());
                }
                return null;
            });
        } catch (Exception e) {
            log.warn("DLQ publish threw (degraded): {}", e.getMessage());
            return CompletableFuture.completedFuture(null);
        }
    }

    private CompletableFuture<Void> send(String topic, KafkaChatMessage event) {
        KafkaTemplate<String, String> template = templateOrNull();
        if (template == null) {
            log.debug("Kafka disabled/unavailable — event {} for chat {} not published",
                    event.getEventType(), event.getChatId());
            return CompletableFuture.completedFuture(null);
        }
        try {
            String key = event.getChatId() != null ? event.getChatId() : event.getMessageId();
            String json = objectMapper.writeValueAsString(event);
            return template.send(topic, key, json).handle((res, ex) -> {
                if (ex != null) {
                    log.warn("Kafka publish failed (topic {}, chat {}): {}", topic, event.getChatId(), ex.getMessage());
                } else {
                    log.debug("Published {} to {}-{} (chat {})", event.getEventType(),
                            res.getRecordMetadata().topic(), res.getRecordMetadata().partition(), event.getChatId());
                }
                return null;
            });
        } catch (Exception e) {
            log.warn("Kafka publish threw (degraded): {}", e.getMessage());
            return CompletableFuture.completedFuture(null);
        }
    }

    private KafkaTemplate<String, String> templateOrNull() {
        if (!enabled) return null;
        try {
            return kafkaTemplateProvider.getIfAvailable();
        } catch (Exception e) {
            return null;
        }
    }
}
