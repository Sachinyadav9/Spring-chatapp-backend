package com.sachin.chatapp.controllers;

import com.sachin.chatapp.config.JwtConstants;
import com.sachin.chatapp.dto.request.UpdatePresenceStatusRequestDTO;
import com.sachin.chatapp.dto.response.ApiResponseDTO;
import com.sachin.chatapp.dto.response.PresenceDTO;
import com.sachin.chatapp.exception.UserException;
import com.sachin.chatapp.infra.redis.model.UserPresence;
import com.sachin.chatapp.infra.redis.model.UserStatus;
import com.sachin.chatapp.model.User;
import com.sachin.chatapp.service.PresenceService;
import com.sachin.chatapp.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;


@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/presence")
public class PresenceController {

    private final UserService userService;
    private final PresenceService presenceService;

    /** POST /api/presence/online — call on login / socket (re)connect. */
    @PostMapping("/online")
    public ResponseEntity<PresenceDTO> setOnline(
            @RequestHeader(JwtConstants.TOKEN_HEADER) String jwt,
            @RequestHeader(value = "X-Session-Id", required = false) String sessionId,
            @RequestHeader(value = "X-Platform", required = false, defaultValue = "web") String platform,
            @RequestHeader(value = "User-Agent", required = false) String userAgent)
            throws UserException {

        User user = userService.findUserByProfile(jwt);
        presenceService.setOnline(user.getId(), sessionId, platform, truncate(userAgent));
        log.info("User {} marked online via REST", user.getEmail());

        return ResponseEntity.ok(dtoFor(user.getId()));
    }

    /** POST /api/presence/heartbeat — call every ~60s while the client is alive. */
    @PostMapping("/heartbeat")
    public ResponseEntity<ApiResponseDTO> heartbeat(
            @RequestHeader(JwtConstants.TOKEN_HEADER) String jwt) throws UserException {

        User user = userService.findUserByProfile(jwt);
        presenceService.heartbeat(user.getId());

        return ResponseEntity.ok(ApiResponseDTO.builder()
                .message("heartbeat ok").status(true).build());
    }

    /** PUT /api/presence/status {"status":"BUSY"} — AWAY | BUSY | INVISIBLE | ONLINE */
    @PutMapping("/status")
    public ResponseEntity<PresenceDTO> setStatus(
            @RequestBody UpdatePresenceStatusRequestDTO req,
            @RequestHeader(JwtConstants.TOKEN_HEADER) String jwt) throws UserException {

        User user = userService.findUserByProfile(jwt);
        UserStatus status = UserStatus.valueOf(req.status().trim().toUpperCase());
        if (status == UserStatus.OFFLINE) {
            presenceService.setOffline(user.getId(), null);
        } else {
            presenceService.setStatus(user.getId(), status);
        }

        return ResponseEntity.ok(dtoFor(user.getId()));
    }


    @PostMapping("/offline")
    public ResponseEntity<ApiResponseDTO> setOffline(
            @RequestHeader(JwtConstants.TOKEN_HEADER) String jwt,
            @RequestHeader(value = "X-Session-Id", required = false) String sessionId)
            throws UserException {

        User user = userService.findUserByProfile(jwt);
        if (sessionId != null) {
            presenceService.setOffline(user.getId(), sessionId);
        } else {
            presenceService.setOffline(user.getId(), null);
            presenceService.removeUserCompletely(user.getId());
        }
        log.info("User {} marked offline via REST", user.getEmail());

        return ResponseEntity.ok(ApiResponseDTO.builder()
                .message("offline").status(true).build());
    }


    @GetMapping("/{userId}")
    public ResponseEntity<PresenceDTO> getPresence(
            @PathVariable UUID userId,
            @RequestHeader(JwtConstants.TOKEN_HEADER) String jwt) throws UserException {

        User requester = userService.findUserByProfile(jwt);
        PresenceDTO dto = dtoFor(userId);
        if (!requester.getId().equals(userId) && UserStatus.INVISIBLE.name().equals(dto.status())) {
            dto = PresenceDTO.builder()
                    .userId(dto.userId()).status(UserStatus.OFFLINE.name()).online(false)
                    .lastSeenAt(dto.lastSeenAt()).build();
        }
        return ResponseEntity.ok(dto);
    }


    @GetMapping("/online")
    public ResponseEntity<Map<String, Object>> onlineUsers(
            @RequestHeader(JwtConstants.TOKEN_HEADER) String jwt) throws UserException {

        User requester = userService.findUserByProfile(jwt);
        List<PresenceDTO> users = presenceService.getOnlineUsers().stream()
                .map(this::dtoFor)
                .filter(d -> !UserStatus.INVISIBLE.name().equals(d.status())
                        || d.userId().equals(requester.getId()))
                .toList();

        return ResponseEntity.ok(Map.of("count", users.size(), "users", users));
    }



    private PresenceDTO dtoFor(UUID userId) {
        UserPresence presence = presenceService.getPresenceOrNull(userId);
        return PresenceDTO.from(userId, presence,
                presenceService.getLastSeenAt(userId).orElse(null));
    }

    private String truncate(String s) {
        return s == null ? null : (s.length() > 128 ? s.substring(0, 128) : s);
    }
}
