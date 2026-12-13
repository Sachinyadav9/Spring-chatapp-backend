package com.sachin.chatapp.infra.redis.util;


public final class RedisKeyUtils {

    public static final String USER_STATUS_PREFIX   = "chat:user:status";
    public static final String USER_PRESENCE_PREFIX = "chat:user:presence";
    public static final String USER_LAST_SEEN_PREFIX = "chat:user:lastseen";
    public static final String USER_SESSIONS_PREFIX = "chat:user:sessions";
    public static final String ONLINE_USERS_SET     = "chat:online:users";

    public static String userStatusKey(String userId)   { return USER_STATUS_PREFIX + ":" + userId; }
    public static String userPresenceKey(String userId) { return USER_PRESENCE_PREFIX + ":" + userId; }
    public static String userLastSeenKey(String userId) { return USER_LAST_SEEN_PREFIX + ":" + userId; }
    public static String userSessionsKey(String userId) { return USER_SESSIONS_PREFIX + ":" + userId; }

    private RedisKeyUtils() {}
}
