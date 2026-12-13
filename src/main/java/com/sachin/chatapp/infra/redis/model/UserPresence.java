package com.sachin.chatapp.infra.redis.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserPresence {
    private String userId;
    private UserStatus status;
    private Instant lastSeenAt;
    private String platform;        
    private String deviceInfo;     
    private String currentSessionId; 
}
