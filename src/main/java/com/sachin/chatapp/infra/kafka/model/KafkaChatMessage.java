package com.sachin.chatapp.infra.kafka.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;


@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KafkaChatMessage {

    public enum EventType {
        MESSAGE_SENT,
        TYPING,
        MESSAGE_DELETED
    }

    private String eventType;
    private String messageId;
    private String chatId;     
    private String senderId;
    private String content;
    private String timestamp;   
    private Boolean typing;    
    private List<String> recipientIds;
}
