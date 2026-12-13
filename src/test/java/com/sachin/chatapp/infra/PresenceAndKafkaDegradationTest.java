package com.sachin.chatapp.infra;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sachin.chatapp.dto.response.UserDTO;
import com.sachin.chatapp.infra.kafka.producer.ChatMessageProducer;
import com.sachin.chatapp.infra.redis.model.UserStatus;
import com.sachin.chatapp.model.User;
import com.sachin.chatapp.service.PresenceService;
import com.sachin.chatapp.service.implementation.PresenceServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;

/**
 * Verifies graceful degradation: with Redis/Kafka disabled (no template bean),
 * presence reads/writes and Kafka publishes are safe no-ops, and DTO defaults
 * stay OFFLINE — so toggling infra off restores the pre-integration behaviour.
 */
class PresenceAndKafkaDegradationTest {

    @SuppressWarnings("unchecked")
    private final ObjectProvider<StringRedisTemplate> noRedis = mock(ObjectProvider.class);

    @SuppressWarnings("unchecked")
    private final ObjectProvider<KafkaTemplate<String, String>> noKafka = mock(ObjectProvider.class);

    private final PresenceService disabledPresence = new PresenceServiceImpl(
            noRedis, new ObjectMapper(), mock(ApplicationEventPublisher.class), false, 300);

    @Test
    void disabledPresenceIsSafeNoOp() {
        UUID userId = UUID.randomUUID();

        assertThatCode(() -> disabledPresence.setOnline(userId, "s1", "web", "ua")).doesNotThrowAnyException();
        assertThatCode(() -> disabledPresence.setOffline(userId, "s1")).doesNotThrowAnyException();
        assertThatCode(() -> disabledPresence.heartbeat(userId)).doesNotThrowAnyException();
        assertThatCode(() -> disabledPresence.setStatus(userId, UserStatus.BUSY)).doesNotThrowAnyException();
        assertThatCode(() -> disabledPresence.handlePresenceExpired(userId)).doesNotThrowAnyException();
        assertThatCode(() -> disabledPresence.removeUserCompletely(userId)).doesNotThrowAnyException();

        assertThat(disabledPresence.isEnabled()).isFalse();
        assertThat(disabledPresence.getStatus(userId)).isEqualTo(UserStatus.OFFLINE);
        assertThat(disabledPresence.isOnline(userId)).isFalse();
        assertThat(disabledPresence.getPresence(userId)).isEmpty();
        assertThat(disabledPresence.getPresenceOrNull(userId)).isNull();
        assertThat(disabledPresence.getLastSeenAt(userId)).isEmpty();
        assertThat(disabledPresence.getOnlineUsers()).isEmpty();
        assertThat(disabledPresence.getOnlineUserCount()).isZero();
    }

    @Test
    void disabledUserDtoDefaultsToOffline() {
        UserDTO dto = UserDTO.fromUser(User.builder()
                .id(UUID.randomUUID()).email("a@b.c").fullName("A").build());

        assertThat(dto.online()).isFalse();
        assertThat(dto.status()).isEqualTo("OFFLINE");
        assertThat(dto.lastSeenAt()).isNull();
    }

    @Test
    void disabledProducerIsSafeNoOp() {
        ChatMessageProducer producer = new ChatMessageProducer(noKafka, new ObjectMapper(), false,
                "chat.messages", "chat.typing", "chat.messages.dlq");

        assertThat(producer.isEnabled()).isFalse();
        assertThatCode(() -> producer.publishToDlq("{\"broken\":true}")).doesNotThrowAnyException();
    }
}
