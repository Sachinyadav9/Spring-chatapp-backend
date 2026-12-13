package com.sachin.chatapp.infra.redis.listener;

import com.sachin.chatapp.infra.redis.util.RedisKeyUtils;
import com.sachin.chatapp.service.PresenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class OnlineStatusKeyspaceListener implements MessageListener {

    private final PresenceService presenceService;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            String key = new String(message.getBody());
            boolean isStatusKey   = key.startsWith(RedisKeyUtils.USER_STATUS_PREFIX + ":");
            boolean isPresenceKey = key.startsWith(RedisKeyUtils.USER_PRESENCE_PREFIX + ":");
            if (!isStatusKey && !isPresenceKey) {
                return;
            }
            UUID userId = UUID.fromString(key.substring(key.lastIndexOf(':') + 1));
            presenceService.handlePresenceExpired(userId);
        } catch (Exception e) {
            log.warn("Presence expiry handling failed: {}", e.getMessage());
        }
    }
}
