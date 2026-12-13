package com.sachin.chatapp.infra.redis.listener;

import com.sachin.chatapp.infra.redis.model.UserPresence;
import com.sachin.chatapp.infra.redis.model.UserStatus;
import org.springframework.context.ApplicationEvent;


public class UserStatusChangedEvent extends ApplicationEvent {

    private final String userId;
    private final UserStatus status;
    private final UserPresence presence;

    public UserStatusChangedEvent(Object source, String userId, UserStatus status, UserPresence presence) {
        super(source);
        this.userId = userId;
        this.status = status;
        this.presence = presence;
    }

    public String getUserId()         { return userId; }
    public UserStatus getStatus()     { return status; }
    public UserPresence getPresence() { return presence; }
}
