package com.whitequantex.auth.service;

import com.whitequantex.auth.dto.UserActivityDto;
import com.whitequantex.auth.dto.UserSessionDto;
import com.whitequantex.auth.entity.UserSessionActivityEntity;
import com.whitequantex.auth.entity.UserSessionEntity;
import com.whitequantex.auth.repository.UserSessionActivityRepository;
import com.whitequantex.auth.repository.UserSessionRepository;
import com.whitequantex.users.entity.UserEntity;
import com.whitequantex.users.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserSessionService {

    private static final long ACTIVE_CACHE_TTL_MS = 15_000L;
    private static final long TOUCH_THROTTLE_MS = 60_000L;
    private static final int MAX_CACHE_ENTRIES = 10_000;

    private record CachedSessionStatus(boolean active, long expiresAtEpochMs) {}

    private final ConcurrentHashMap<String, CachedSessionStatus> activeSessionCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> lastTouchCache = new ConcurrentHashMap<>();

    private final UserSessionRepository userSessionRepository;
    private final UserSessionActivityRepository userSessionActivityRepository;
    private final UserRepository userRepository;

    public static String hashToken(String token) {
        if (token == null || token.isBlank()) {
            return "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(token.trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private void evictCache(String tokenHash) {
        if (tokenHash != null && !tokenHash.isEmpty()) {
            activeSessionCache.remove(tokenHash);
            lastTouchCache.remove(tokenHash);
        }
    }

    private void putActiveCache(String tokenHash, boolean active) {
        if (activeSessionCache.size() >= MAX_CACHE_ENTRIES) {
            long nowMs = System.currentTimeMillis();
            activeSessionCache.entrySet().removeIf(e -> e.getValue().expiresAtEpochMs() <= nowMs);
            if (activeSessionCache.size() >= MAX_CACHE_ENTRIES) {
                activeSessionCache.clear();
            }
        }
        activeSessionCache.put(tokenHash, new CachedSessionStatus(active, System.currentTimeMillis() + ACTIVE_CACHE_TTL_MS));
    }

    @Transactional
    public UserSessionEntity createSession(UserEntity user, String token, HttpServletRequest request) {
        String ipAddress = extractClientIp(request);
        String userAgent = request != null ? request.getHeader("User-Agent") : "Unknown";
        String deviceType = detectDeviceType(userAgent);
        String browser = detectBrowser(userAgent);
        String os = detectOperatingSystem(userAgent);
        String location = resolveLocation(ipAddress);

        Instant now = Instant.now();
        Instant expiresAt = now.plus(Duration.ofDays(7));
        String tokenHash = hashToken(token);

        UserSessionEntity session = UserSessionEntity.builder()
                .user(user)
                .sessionToken(tokenHash)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .deviceType(deviceType)
                .browser(browser)
                .operatingSystem(os)
                .location(location)
                .isActive(true)
                .loginAt(now)
                .lastActivityAt(now)
                .expiresAt(expiresAt)
                .build();

        session = userSessionRepository.save(session);

        // Record initial LOGIN activity
        UserSessionActivityEntity activity = UserSessionActivityEntity.builder()
                .session(session)
                .user(user)
                .activityType("LOGIN")
                .activityName("User Authenticated Session")
                .path(request != null ? request.getRequestURI() : "/api/auth/login")
                .metadata(String.format("Logged in on %s (%s) from %s", browser, os, ipAddress))
                .ipAddress(ipAddress)
                .createdAt(now)
                .build();

        userSessionActivityRepository.save(activity);
        putActiveCache(tokenHash, true);
        lastTouchCache.put(tokenHash, System.currentTimeMillis());
        log.info("Created session {} for user {}", session.getId(), user.getEmail());

        return session;
    }

    @Transactional(readOnly = true)
    public boolean isSessionActive(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        String tokenHash = hashToken(token);
        long nowMs = System.currentTimeMillis();
        CachedSessionStatus cached = activeSessionCache.get(tokenHash);
        if (cached != null && cached.expiresAtEpochMs() > nowMs) {
            return cached.active();
        }

        Optional<UserSessionEntity> sessionOpt = userSessionRepository.findBySessionTokenAndIsActiveTrue(tokenHash);
        boolean active = false;
        if (sessionOpt.isPresent()) {
            UserSessionEntity session = sessionOpt.get();
            active = !session.getExpiresAt().isBefore(Instant.now()) && Boolean.TRUE.equals(session.getIsActive());
        }
        putActiveCache(tokenHash, active);
        return active;
    }

    @Transactional
    public void touchSession(String token) {
        if (token == null || token.isBlank()) return;
        String tokenHash = hashToken(token);
        long nowMs = System.currentTimeMillis();
        Long lastTouched = lastTouchCache.get(tokenHash);
        if (lastTouched != null && (nowMs - lastTouched) < TOUCH_THROTTLE_MS) {
            return;
        }
        if (lastTouchCache.size() >= MAX_CACHE_ENTRIES) {
            lastTouchCache.entrySet().removeIf(e -> (nowMs - e.getValue()) >= TOUCH_THROTTLE_MS);
            if (lastTouchCache.size() >= MAX_CACHE_ENTRIES) {
                lastTouchCache.clear();
            }
        }
        lastTouchCache.put(tokenHash, nowMs);
        userSessionRepository.findBySessionTokenAndIsActiveTrue(tokenHash).ifPresent(session -> {
            session.setLastActivityAt(Instant.now());
            userSessionRepository.save(session);
        });
    }

    @Transactional
    public void recordActivity(
            UUID userId,
            String token,
            String activityType,
            String activityName,
            String path,
            String metadata,
            HttpServletRequest request
    ) {
        UserEntity user = userRepository.findById(userId).orElse(null);
        if (user == null) return;

        UserSessionEntity session = null;
        if (token != null && !token.isBlank()) {
            String tokenHash = hashToken(token);
            session = userSessionRepository.findBySessionToken(tokenHash).orElse(null);
            if (session != null && Boolean.TRUE.equals(session.getIsActive())) {
                session.setLastActivityAt(Instant.now());
                userSessionRepository.save(session);
                lastTouchCache.put(tokenHash, System.currentTimeMillis());
            }
        }

        String ipAddress = extractClientIp(request);
        UserSessionActivityEntity activity = UserSessionActivityEntity.builder()
                .session(session)
                .user(user)
                .activityType(activityType != null ? activityType.toUpperCase() : "INTERACTION")
                .activityName(activityName != null ? activityName : "User Activity")
                .path(path)
                .metadata(metadata)
                .ipAddress(ipAddress)
                .createdAt(Instant.now())
                .build();

        userSessionActivityRepository.save(activity);
    }

    @Transactional
    public void terminateSession(String token, HttpServletRequest request) {
        if (token == null || token.isBlank()) return;
        String tokenHash = hashToken(token);
        evictCache(tokenHash);

        Optional<UserSessionEntity> sessionOpt = userSessionRepository.findBySessionToken(tokenHash);
        if (sessionOpt.isPresent()) {
            UserSessionEntity session = sessionOpt.get();
            String ipAddress = extractClientIp(request);

            // Record LOGOUT audit activity before session deletion
            UserSessionActivityEntity activity = UserSessionActivityEntity.builder()
                    .session(null) // Unlinked since session is being deleted
                    .user(session.getUser())
                    .activityType("LOGOUT")
                    .activityName("User Logged Out")
                    .path(request != null ? request.getRequestURI() : "/api/auth/logout")
                    .metadata("Session terminated and deleted from server")
                    .ipAddress(ipAddress)
                    .createdAt(Instant.now())
                    .build();
            userSessionActivityRepository.save(activity);

            // Delete user's active session
            userSessionRepository.delete(session);
            log.info("Deleted session {} for user {}", session.getId(), session.getUser().getEmail());
        }
    }

    @Transactional
    public boolean deleteSessionById(UUID sessionId, UUID userId) {
        Optional<UserSessionEntity> sessionOpt = userSessionRepository.findById(sessionId);
        if (sessionOpt.isPresent()) {
            UserSessionEntity session = sessionOpt.get();
            if (session.getUser().getId().equals(userId)) {
                UserSessionActivityEntity activity = UserSessionActivityEntity.builder()
                        .session(null)
                        .user(session.getUser())
                        .activityType("LOGOUT")
                        .activityName("Session Revoked")
                        .path("/api/auth/sessions/" + sessionId)
                        .metadata("Session revoked by user request")
                        .ipAddress(session.getIpAddress())
                        .createdAt(Instant.now())
                        .build();
                userSessionActivityRepository.save(activity);

                evictCache(session.getSessionToken());
                userSessionRepository.delete(session);
                return true;
            }
        }
        return false;
    }

    @Transactional(readOnly = true)
    public Optional<UserSessionDto> getCurrentSession(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        return userSessionRepository.findBySessionToken(hashToken(token))
                .map(s -> toDto(s, true));
    }

    @Transactional(readOnly = true)
    public List<UserSessionDto> getActiveSessions(UUID userId, String currentToken) {
        String currentTokenHash = currentToken != null && !currentToken.isBlank() ? hashToken(currentToken) : null;
        List<UserSessionEntity> sessions = userSessionRepository.findByUserIdAndIsActiveTrueOrderByLastActivityAtDesc(userId);
        return sessions.stream()
                .map(s -> toDto(s, currentTokenHash != null && currentTokenHash.equals(s.getSessionToken())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UserActivityDto> getUserActivities(UUID userId, int limit) {
        int max = Math.min(Math.max(limit, 1), 100);
        List<UserSessionActivityEntity> activities = userSessionActivityRepository
                .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, max));

        return activities.stream().map(a -> UserActivityDto.builder()
                .id(a.getId())
                .sessionId(a.getSession() != null ? a.getSession().getId() : null)
                .userId(a.getUser().getId())
                .activityType(a.getActivityType())
                .activityName(a.getActivityName())
                .path(a.getPath())
                .metadata(a.getMetadata())
                .ipAddress(a.getIpAddress())
                .createdAt(a.getCreatedAt())
                .build()
        ).toList();
    }

    private UserSessionDto toDto(UserSessionEntity s, boolean isCurrent) {
        return UserSessionDto.builder()
                .id(s.getId())
                .userId(s.getUser().getId())
                .userEmail(s.getUser().getEmail())
                .userDisplayName(s.getUser().getDisplayName())
                .ipAddress(s.getIpAddress())
                .userAgent(s.getUserAgent())
                .deviceType(s.getDeviceType())
                .browser(s.getBrowser())
                .operatingSystem(s.getOperatingSystem())
                .location(s.getLocation())
                .isActive(s.getIsActive())
                .isCurrent(isCurrent)
                .loginAt(s.getLoginAt())
                .lastActivityAt(s.getLastActivityAt())
                .expiresAt(s.getExpiresAt())
                .logoutAt(s.getLogoutAt())
                .build();
    }

    public String extractClientIp(HttpServletRequest request) {
        if (request == null) return "127.0.0.1";
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("HTTP_CLIENT_IP");
        }
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("HTTP_X_FORWARDED_FOR");
        }
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        if ("0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip)) {
            return "127.0.0.1";
        }
        return ip != null ? ip : "127.0.0.1";
    }

    private String detectDeviceType(String userAgent) {
        if (userAgent == null) return "Desktop";
        String ua = userAgent.toLowerCase();
        if (ua.contains("tablet") || ua.contains("ipad")) return "Tablet";
        if (ua.contains("mobile") || ua.contains("iphone") || ua.contains("android")) return "Mobile";
        return "Desktop";
    }

    private String detectBrowser(String userAgent) {
        if (userAgent == null) return "Unknown Browser";
        String ua = userAgent.toLowerCase();
        if (ua.contains("edg/")) return "Microsoft Edge";
        if (ua.contains("chrome/") && !ua.contains("edg/")) return "Google Chrome";
        if (ua.contains("safari/") && !ua.contains("chrome/")) return "Apple Safari";
        if (ua.contains("firefox/")) return "Mozilla Firefox";
        if (ua.contains("opr/") || ua.contains("opera/")) return "Opera";
        return "Web Browser";
    }

    private String detectOperatingSystem(String userAgent) {
        if (userAgent == null) return "Unknown OS";
        String ua = userAgent.toLowerCase();
        if (ua.contains("windows nt 10.0") || ua.contains("windows nt 11.0")) return "Windows 11 / 10";
        if (ua.contains("windows")) return "Windows";
        if (ua.contains("mac os x")) return "macOS";
        if (ua.contains("android")) return "Android";
        if (ua.contains("iphone") || ua.contains("ipad") || ua.contains("ios")) return "iOS";
        if (ua.contains("linux")) return "Linux";
        return "Unknown OS";
    }

    private String resolveLocation(String ip) {
        if (ip == null || ip.startsWith("127.") || ip.startsWith("192.168.") || ip.startsWith("10.") || "127.0.0.1".equals(ip)) {
            return "Localhost (Development Session)";
        }
        return "Connected Network";
    }
}
