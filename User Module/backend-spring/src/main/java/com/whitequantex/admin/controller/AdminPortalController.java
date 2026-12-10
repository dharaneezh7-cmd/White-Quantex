package com.whitequantex.admin.controller;

import com.whitequantex.admin.entity.PlatformSectionControlEntity;
import com.whitequantex.admin.repository.PlatformSectionControlRepository;
import com.whitequantex.auth.repository.UserSessionRepository;
import com.whitequantex.auth.service.UserSessionService;
import com.whitequantex.common.ApiResponse;
import com.whitequantex.security.JwtTokenService;
import com.whitequantex.users.entity.UserEntity;
import com.whitequantex.users.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Slf4j
public class AdminPortalController {

    private static final List<String> SECTION_ORDER = List.of("explore", "venture", "market", "holding", "community");

    private final UserRepository userRepository;
    private final UserSessionRepository userSessionRepository;
    private final PlatformSectionControlRepository sectionControlRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final UserSessionService userSessionService;

    @Value("${app.admin.email:admin@whitequantex.com}")
    private String defaultAdminEmail;

    @Value("${app.admin.password:Admin@123}")
    private String defaultAdminPassword;

    @PostConstruct
    public void ensureAdminSeeded() {
        try {
            Optional<UserEntity> existing = userRepository.findByEmail(defaultAdminEmail.toLowerCase());
            if (existing.isEmpty()) {
                UserEntity adminUser = UserEntity.builder()
                        .email(defaultAdminEmail.toLowerCase())
                        .username("admin")
                        .firstName("Platform")
                        .lastName("Admin")
                        .displayName("White Quantex Admin")
                        .passwordHash(passwordEncoder.encode(defaultAdminPassword))
                        .primaryRole("ADMIN")
                        .accountType("admin")
                        .verificationLevel("PLATINUM")
                        .kycStatus("VERIFIED")
                        .trustScore(100)
                        .isEmailVerified(true)
                        .isActive(true)
                        .createdAt(Instant.now())
                        .updatedAt(Instant.now())
                        .build();
                userRepository.save(adminUser);
                log.info("Seeded default ADMIN user: {}", defaultAdminEmail);
            } else {
                UserEntity admin = existing.get();
                if (!"ADMIN".equalsIgnoreCase(admin.getPrimaryRole())) {
                    admin.setPrimaryRole("ADMIN");
                    admin.setUpdatedAt(Instant.now());
                    userRepository.save(admin);
                }
            }
        } catch (Exception e) {
            log.warn("Admin seed check skipped or deferred: {}", e.getMessage());
        }
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminLogin(
            @RequestBody AdminLoginRequest body,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        String identifier = body.getIdentifier();
        if (identifier == null || identifier.isBlank()) {
            identifier = body.getEmail();
        }
        if (identifier == null || identifier.isBlank()) {
            identifier = body.getUsername();
        }

        if (identifier == null || identifier.isBlank() || body.getPassword() == null || body.getPassword().isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error("Admin email/username and password are required."));
        }

        String trimmed = identifier.trim();
        Optional<UserEntity> userOpt = userRepository.findByEmail(trimmed.toLowerCase());
        if (userOpt.isEmpty()) {
            userOpt = userRepository.findByUsername(trimmed);
        }

        if (userOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Invalid administrator credentials."));
        }

        UserEntity user = userOpt.get();
        if (!passwordEncoder.matches(body.getPassword(), user.getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Invalid administrator credentials."));
        }

        if (!"ADMIN".equalsIgnoreCase(user.getPrimaryRole())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Access denied. Administrator role is required."));
        }

        String token = jwtTokenService.generateToken(user.getId(), user.getEmail(), "ADMIN");
        userSessionService.createSession(user, token, request);

        ResponseCookie cookie = ResponseCookie.from("wq_auth_token", token)
                .httpOnly(true)
                .secure(false)
                .sameSite("Strict")
                .path("/")
                .maxAge(Duration.ofDays(7))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        response.addHeader("Authorization", "Bearer " + token);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("user", toUserSummary(user));
        payload.put("token", token);

        return ResponseEntity.ok(ApiResponse.success(payload, "Administrator login successful"));
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<Map<String, Object>>> listAllUsers(HttpServletRequest request) {
        UserEntity admin = resolveAdminUser(request);
        if (admin == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Administrator authentication required."));
        }

        List<UserEntity> allUsers = userRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
        List<Map<String, Object>> userDtos = new ArrayList<>();
        long activeCount = 0;

        for (UserEntity u : allUsers) {
            if (Boolean.TRUE.equals(u.getIsActive())) {
                activeCount++;
            }
            userDtos.add(toUserSummary(u));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalUsers", userDtos.size());
        result.put("activeUsers", activeCount);
        result.put("users", userDtos);

        return ResponseEntity.ok(ApiResponse.success(result, "Users retrieved successfully"));
    }

    @GetMapping("/users/{userId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getUserDetail(
            @PathVariable UUID userId,
            HttpServletRequest request
    ) {
        UserEntity admin = resolveAdminUser(request);
        if (admin == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Administrator authentication required."));
        }

        Optional<UserEntity> targetOpt = userRepository.findById(userId);
        if (targetOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("User not found."));
        }

        return ResponseEntity.ok(ApiResponse.success(
                Map.of("user", toUserSummary(targetOpt.get())),
                "User details retrieved"
        ));
    }

    @Transactional
    @RequestMapping(value = "/users/{userId}/ban", method = {RequestMethod.PATCH, RequestMethod.PUT})
    public ResponseEntity<ApiResponse<Map<String, Object>>> banOrUnbanUser(
            @PathVariable UUID userId,
            @RequestBody(required = false) BanUserRequest body,
            HttpServletRequest request
    ) {
        UserEntity admin = resolveAdminUser(request);
        if (admin == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Administrator authentication required."));
        }

        Optional<UserEntity> targetOpt = userRepository.findById(userId);
        if (targetOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("User not found."));
        }

        UserEntity target = targetOpt.get();
        if ("ADMIN".equalsIgnoreCase(target.getPrimaryRole()) || target.getId().equals(admin.getId())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error("Administrator accounts cannot be banned."));
        }

        boolean shouldBan = body != null && body.getBanned() != null
                ? body.getBanned()
                : Boolean.TRUE.equals(target.getIsActive());

        target.setIsActive(!shouldBan);
        target.setUpdatedAt(Instant.now());
        userRepository.save(target);

        return ResponseEntity.ok(ApiResponse.success(
                Map.of("user", toUserSummary(target), "banned", shouldBan),
                shouldBan ? "User has been banned." : "User has been unbanned."
        ));
    }

    @Transactional
    @DeleteMapping("/users/{userId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteUser(
            @PathVariable UUID userId,
            HttpServletRequest request
    ) {
        UserEntity admin = resolveAdminUser(request);
        if (admin == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Administrator authentication required."));
        }

        Optional<UserEntity> targetOpt = userRepository.findById(userId);
        if (targetOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("User not found."));
        }

        UserEntity target = targetOpt.get();
        if ("ADMIN".equalsIgnoreCase(target.getPrimaryRole()) || target.getId().equals(admin.getId())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error("Administrator accounts cannot be deleted."));
        }

        userSessionRepository.deleteByUserId(target.getId());
        userRepository.delete(target);

        return ResponseEntity.ok(ApiResponse.success(
                Map.of("deletedUserId", userId),
                "User account deleted successfully."
        ));
    }

    @GetMapping("/sections")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSections(HttpServletRequest request) {
        UserEntity admin = resolveAdminUser(request);
        if (admin == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Administrator authentication required."));
        }

        List<PlatformSectionControlEntity> ordered = getOrderedSections();
        Map<String, Boolean> statusMap = new LinkedHashMap<>();
        for (PlatformSectionControlEntity item : ordered) {
            statusMap.put(item.getSectionKey(), Boolean.TRUE.equals(item.getEnabled()));
        }

        return ResponseEntity.ok(ApiResponse.success(
                Map.of("sections", ordered, "statusMap", statusMap),
                "Section controls retrieved"
        ));
    }

    @RequestMapping(value = "/sections/{sectionKey}", method = {RequestMethod.PUT, RequestMethod.PATCH})
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateSectionStatus(
            @PathVariable String sectionKey,
            @RequestBody SectionToggleRequest body,
            HttpServletRequest request
    ) {
        UserEntity admin = resolveAdminUser(request);
        if (admin == null) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Administrator authentication required."));
        }

        String normalizedKey = sectionKey == null ? "" : sectionKey.trim().toLowerCase();
        if (!SECTION_ORDER.contains(normalizedKey)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error("Invalid section key. Allowed: " + SECTION_ORDER));
        }

        PlatformSectionControlEntity entity = sectionControlRepository.findById(normalizedKey)
                .orElseGet(() -> PlatformSectionControlEntity.builder()
                        .sectionKey(normalizedKey)
                        .label(capitalize(normalizedKey))
                        .enabled(true)
                        .build());

        boolean nextEnabled = body.getEnabled() != null ? body.getEnabled() : !Boolean.TRUE.equals(entity.getEnabled());
        entity.setEnabled(nextEnabled);
        entity.setUpdatedAt(Instant.now());
        entity.setUpdatedBy(admin.getEmail());
        sectionControlRepository.save(entity);

        List<PlatformSectionControlEntity> ordered = getOrderedSections();
        Map<String, Boolean> statusMap = new LinkedHashMap<>();
        for (PlatformSectionControlEntity item : ordered) {
            statusMap.put(item.getSectionKey(), Boolean.TRUE.equals(item.getEnabled()));
        }

        return ResponseEntity.ok(ApiResponse.success(
                Map.of("updated", entity, "sections", ordered, "statusMap", statusMap),
                "Section '" + normalizedKey + "' is now " + (nextEnabled ? "enabled" : "disabled")
        ));
    }

    private List<PlatformSectionControlEntity> getOrderedSections() {
        List<PlatformSectionControlEntity> all = sectionControlRepository.findAll();
        Map<String, PlatformSectionControlEntity> map = new LinkedHashMap<>();
        for (PlatformSectionControlEntity e : all) {
            map.put(e.getSectionKey(), e);
        }
        List<PlatformSectionControlEntity> ordered = new ArrayList<>();
        for (String key : SECTION_ORDER) {
            PlatformSectionControlEntity found = map.get(key);
            if (found != null) {
                ordered.add(found);
            }
        }
        return ordered;
    }

    private UserEntity resolveAdminUser(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UUID principalUserId) {
            Optional<UserEntity> opt = userRepository.findById(principalUserId);
            if (opt.isPresent() && "ADMIN".equalsIgnoreCase(opt.get().getPrimaryRole())) {
                return opt.get();
            }
        }

        String token = extractToken(request);
        if (token != null && jwtTokenService.validateToken(token) && userSessionService.isSessionActive(token)) {
            UUID userId = jwtTokenService.getUserIdFromToken(token);
            if (userId != null) {
                Optional<UserEntity> opt = userRepository.findById(userId);
                if (opt.isPresent() && "ADMIN".equalsIgnoreCase(opt.get().getPrimaryRole())) {
                    return opt.get();
                }
            }
        }
        return null;
    }

    private String extractToken(HttpServletRequest request) {
        if (request.getCookies() != null) {
            for (Cookie c : request.getCookies()) {
                if ("wq_auth_token".equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank()) {
                    return c.getValue();
                }
            }
        }
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7).trim();
        }
        return null;
    }

    private Map<String, Object> toUserSummary(UserEntity u) {
        String displayName = u.getDisplayName();
        if (displayName == null || displayName.isBlank()) {
            displayName = ((u.getFirstName() != null ? u.getFirstName() : "") + " " + (u.getLastName() != null ? u.getLastName() : "")).trim();
        }
        String username = u.getUsername();
        if (username == null || username.isBlank()) {
            username = u.getEmail();
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", u.getId());
        map.put("username", username);
        map.put("displayName", displayName);
        map.put("firstName", u.getFirstName());
        map.put("lastName", u.getLastName());
        map.put("email", u.getEmail());
        map.put("primaryRole", u.getPrimaryRole());
        map.put("isActive", u.getIsActive());
        map.put("age", u.getAge());
        map.put("occupation", u.getOccupation());
        map.put("dateOfBirth", u.getDateOfBirth());
        map.put("gender", u.getGender());
        map.put("city", u.getCity());
        map.put("state", u.getState());
        map.put("country", u.getCountry());
        map.put("location", u.getLocation());
        map.put("verificationLevel", u.getVerificationLevel());
        map.put("kycStatus", u.getKycStatus());
        map.put("trustScore", u.getTrustScore());
        map.put("isEmailVerified", u.getIsEmailVerified());
        map.put("createdAt", u.getCreatedAt());
        map.put("updatedAt", u.getUpdatedAt());
        return map;
    }

    private String capitalize(String value) {
        if (value == null || value.isEmpty()) return value;
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    @Data
    public static class AdminLoginRequest {
        private String email;
        private String username;
        private String identifier;
        private String password;
    }

    @Data
    public static class SectionToggleRequest {
        private Boolean enabled;
    }

    @Data
    public static class BanUserRequest {
        private Boolean banned;
    }
}
