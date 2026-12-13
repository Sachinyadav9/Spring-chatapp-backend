package com.sachin.chatapp.dto.request;

/** Body for PUT /api/presence/status — e.g. {"status":"BUSY"} (ONLINE|AWAY|BUSY|INVISIBLE). */
public record UpdatePresenceStatusRequestDTO(String status) {
}
