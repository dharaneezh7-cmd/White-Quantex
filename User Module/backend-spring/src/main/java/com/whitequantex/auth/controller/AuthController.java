package com.whitequantex.auth.controller;

import com.whitequantex.auth.dto.RecordActivityRequest;
import com.whitequantex.auth.dto.UpdateProfileRequest;
import com.whitequantex.auth.dto.UserActivityDto;
import com.whitequantex.auth.dto.UserSessionDto;
import com.whitequantex.auth.entity.OtpVerificationEntity;
import com.whitequantex.auth.entity.UserSessionEntity;
import com.whitequantex.auth.repository.OtpVerificationRepository;
import com.whitequantex.auth.service.EmailService;
import com.whitequantex.auth.service.UserSessionService;
import com.whitequantex.common.ApiResponse;
import com.whitequantex.security.JwtTokenService;
import com.whitequantex.users.entity.UserEntity;
import com.whitequantex.users.repository.UserRepository;
import com.whitequantex.users.service.UserRoleSyncService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final UserRepository userRepository;
    private final UserRoleSyncService userRoleSyncService;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final UserSessionService userSessionService;
    private final EmailService emailService;
    private final OtpVerificationRepository otpVerificationRepository;

    @Value("${app.features.demo-enabled:false}")
    private boolean demoEnabled;

    private String generateAndSaveOtp(String email, String purpose) {
        String emailKey = email.trim().toLowerCase();
        String otp = String.format("%06d", new SecureRandom().nextInt(1_000_000));
        OtpVerificationEntity entity = OtpVerificationEntity.builder()
                .email(emailKey)
                .otpCode(otp)
                .purpose(purpose)
                .expiresAt(LocalDateTime.now().plusMinutes(1))
                .verified(false)
                .createdAt(LocalDateTime.now())
                .build();
        otpVerificationRepository.save(entity);
        return otp;
    }

    private boolean isHttpsRequest(HttpServletRequest request) {
        if (request == null) return false;
        if (request.isSecure()) return true;
        String forwardedProto = request.getHeader("X-Forwarded-Proto");
        return forwardedProto != null && forwardedProto.toLowerCase().contains("https");
    }

    private String attachAuthCookie(HttpServletResponse response, UserEntity user, HttpServletRequest request) {
        String token = jwtTokenService.generateToken(user.getId(), user.getEmail(), user.getPrimaryRole());
        
        // Track and persist active session in the database
        userSessionService.createSession(user, token, request);

        boolean isHttps = isHttpsRequest(request);
        ResponseCookie cookie = ResponseCookie.from("wq_auth_token", token)
                .httpOnly(true)
                .secure(isHttps)
                .sameSite(isHttps ? "None" : "Lax")
                .path("/")
                .maxAge(Duration.ofDays(7))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        response.addHeader("Authorization", "Bearer " + token);
        return token;
    }

    private void clearAuthCookie(HttpServletResponse response, HttpServletRequest request) {
        boolean isHttps = isHttpsRequest(request);
        ResponseCookie cookie = ResponseCookie.from("wq_auth_token", "")
                .httpOnly(true)
                .secure(isHttps)
                .sameSite(isHttps ? "None" : "Lax")
                .path("/")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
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

    private UUID getAuthenticatedUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UUID principalUserId) {
            return principalUserId;
        }
        return null;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserEntity>> register(
            @RequestBody RegisterRequest req,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        if (req.getEmail() != null && userRepository.existsByEmail(req.getEmail())) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Email address already registered."));
        }

        String fullName = req.getName() != null ? req.getName().trim() : "";
        String derivedFirst = req.getFirstName() != null ? req.getFirstName().trim() : "";
        String derivedLast = req.getLastName() != null ? req.getLastName().trim() : "";
        if (derivedFirst.isEmpty() && !fullName.isEmpty()) {
            int spaceIdx = fullName.indexOf(' ');
            if (spaceIdx > 0) {
                derivedFirst = fullName.substring(0, spaceIdx).trim();
                derivedLast = fullName.substring(spaceIdx + 1).trim();
            } else {
                derivedFirst = fullName;
            }
        }
        String displayName = !fullName.isEmpty()
                ? fullName
                : ((derivedFirst + " " + derivedLast).trim().isEmpty() ? "User" : (derivedFirst + " " + derivedLast).trim());

        LocalDate dob = null;
        if (req.getDateOfBirth() != null && !req.getDateOfBirth().isBlank()) {
            try {
                dob = LocalDate.parse(req.getDateOfBirth().trim());
            } catch (Exception e) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Invalid date of birth format. Expected YYYY-MM-DD."));
            }
        }

        String city = req.getCity() != null ? req.getCity().trim() : null;
        String state = req.getState() != null ? req.getState().trim() : null;
        String country = req.getCountry() != null ? req.getCountry().trim() : null;
        List<String> locParts = new java.util.ArrayList<>();
        if (city != null && !city.isEmpty()) locParts.add(city);
        if (state != null && !state.isEmpty()) locParts.add(state);
        if (country != null && !country.isEmpty()) locParts.add(country);
        String combinedLocation = locParts.isEmpty() ? null : String.join(", ", locParts);

        UserEntity user = UserEntity.builder()
                .email(req.getEmail())
                .passwordHash(passwordEncoder.encode(req.getPassword() != null ? req.getPassword() : "defaultPass"))
                .firstName(derivedFirst.isEmpty() ? "User" : derivedFirst)
                .lastName(derivedLast)
                .displayName(displayName)
                .username((req.getEmail() != null ? req.getEmail().split("@")[0] : "user") + "_" + UUID.randomUUID().toString().substring(0, 4))
                .age(req.getAge())
                .occupation(req.getOccupation() != null ? req.getOccupation().trim() : null)
                .dateOfBirth(dob)
                .gender(req.getGender() != null ? req.getGender().trim() : null)
                .city(city)
                .state(state)
                .country(country)
                .location(combinedLocation)
                .primaryRole("USER")
                .verificationLevel("NONE")
                .kycStatus("NOT_STARTED")
                .trustScore(40)
                .isEmailVerified(false)
                .isActive(true)
                .build();

        user = userRepository.save(user);

        // Attach secure HttpOnly JWT session cookie and create active session in database
        attachAuthCookie(response, user, request);

        // Seed and send verification OTP for newly registered email
        if (req.getEmail() != null && !req.getEmail().isBlank()) {
            String regOtp = generateAndSaveOtp(req.getEmail(), "Account Verification");
            try {
                emailService.sendOtpEmail(req.getEmail().trim(), regOtp, "Account Verification");
            } catch (Exception mailEx) {
                log.warn("Failed to send registration OTP email to {}: {}", req.getEmail(), mailEx.getMessage());
            }
        }

        return ResponseEntity.ok(ApiResponse.success(user, "WQ identity created successfully. Please verify your email to continue. KYC status is NOT_STARTED."));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<UserEntity>> login(
            @RequestBody LoginRequest req,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        if (demoEnabled && "demo@whitequantex.com".equalsIgnoreCase(req.getEmail()) &&
            ("demo123".equals(req.getPassword()) || "password123".equals(req.getPassword()))) {
            UserEntity demo = getOrCreateDemoUser();
            attachAuthCookie(response, demo, request);
            return ResponseEntity.ok(ApiResponse.success(demo, "Demo Investor session authenticated"));
        }

        UserEntity user = userRepository.findByEmail(req.getEmail())
                .orElse(null);

        if (user == null || !passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            return ResponseEntity.status(401).body(ApiResponse.error("Invalid email or password."));
        }

        attachAuthCookie(response, user, request);
        return ResponseEntity.ok(ApiResponse.success(user, "Authenticated successfully"));
    }

    @PostMapping("/demo-login")
    public ResponseEntity<ApiResponse<UserEntity>> demoLogin(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        if (!demoEnabled) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("Demo login is disabled in this environment."));
        }
        UserEntity demo = getOrCreateDemoUser();
        attachAuthCookie(response, demo, request);
        return ResponseEntity.ok(ApiResponse.success(demo, "Authenticated as Demo Investor (Alexander Vance)"));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserEntity>> me(HttpServletRequest request) {
        UUID principalUserId = getAuthenticatedUserId();
        if (principalUserId != null) {
            UserEntity user = userRepository.findById(principalUserId).orElse(null);
            if (user != null) {
                return ResponseEntity.ok(ApiResponse.success(user, "Authenticated session identity retrieved"));
            }
        }

        // If not authenticated via token/session, check if valid session token is provided
        String token = extractToken(request);
        if (token != null && userSessionService.isSessionActive(token)) {
            UUID userId = jwtTokenService.getUserIdFromToken(token);
            if (userId != null) {
                UserEntity user = userRepository.findById(userId).orElse(null);
                if (user != null) {
                    return ResponseEntity.ok(ApiResponse.success(user, "Authenticated session identity retrieved"));
                }
            }
        }

        // Check X-WQ-User-Id header attached by frontend client
        String headerUserId = request.getHeader("X-WQ-User-Id");
        if (headerUserId != null && !headerUserId.isBlank()) {
            try {
                UUID parsedId = UUID.fromString(headerUserId.trim());
                UserEntity user = userRepository.findById(parsedId).orElse(null);
                if (user != null) {
                    return ResponseEntity.ok(ApiResponse.success(user, "User profile retrieved from database via user ID header"));
                }
            } catch (Exception ignored) {}
        }

        // Check X-WQ-User-Email header or X-WQ-User-Username header
        String headerEmail = request.getHeader("X-WQ-User-Email");
        if (headerEmail != null && !headerEmail.isBlank()) {
            UserEntity user = userRepository.findByEmail(headerEmail.trim()).orElse(null);
            if (user != null) {
                return ResponseEntity.ok(ApiResponse.success(user, "User profile retrieved from database via email header"));
            }
        }

        String headerUsername = request.getHeader("X-WQ-User-Username");
        if (headerUsername != null && !headerUsername.isBlank()) {
            UserEntity user = userRepository.findByUsername(headerUsername.trim()).orElse(null);
            if (user != null) {
                return ResponseEntity.ok(ApiResponse.success(user, "User profile retrieved from database via username header"));
            }
        }

        // Check query parameters
        String qUserId = request.getParameter("userId");
        if (qUserId != null && !qUserId.isBlank()) {
            try {
                UUID parsedId = UUID.fromString(qUserId.trim());
                UserEntity user = userRepository.findById(parsedId).orElse(null);
                if (user != null) {
                    return ResponseEntity.ok(ApiResponse.success(user, "User profile retrieved from database via query param"));
                }
            } catch (Exception ignored) {}
        }

        String qUsername = request.getParameter("username");
        if (qUsername != null && !qUsername.isBlank()) {
            UserEntity user = userRepository.findByUsername(qUsername.trim()).orElse(null);
            if (user != null) {
                return ResponseEntity.ok(ApiResponse.success(user, "User profile retrieved from database via query param"));
            }
        }

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.error("No active authenticated session found. Please log in."));
    }

    @GetMapping("/profile")
    public ResponseEntity<ApiResponse<UserEntity>> getProfile(HttpServletRequest request) {
        return me(request);
    }

    @PutMapping({"/profile", "/me"})
    public ResponseEntity<ApiResponse<UserEntity>> updateProfile(
            @RequestBody UpdateProfileRequest req,
            @RequestHeader(value = "X-WQ-User-Id", required = false) String userIdHeader,
            HttpServletRequest request
    ) {
        UUID userId = getAuthenticatedUserId();
        if (userId == null) {
            String token = extractToken(request);
            if (token != null && userSessionService.isSessionActive(token)) {
                userId = jwtTokenService.getUserIdFromToken(token);
            }
        }
        if (userId == null && userIdHeader != null && !userIdHeader.isBlank()) {
            try {
                userId = UUID.fromString(userIdHeader.trim());
            } catch (Exception ignored) {}
        }
        if (userId == null && req.getId() != null) {
            userId = req.getId();
        }
        if (userId == null && req.getWqUserId() != null && !req.getWqUserId().isBlank()) {
            try {
                userId = UUID.fromString(req.getWqUserId().trim());
            } catch (Exception ignored) {}
        }

        UserEntity user = null;
        if (userId != null) {
            user = userRepository.findById(userId).orElse(null);
        }

        if (user == null && req.getUsername() != null && !req.getUsername().isBlank()) {
            user = userRepository.findByUsername(req.getUsername().trim()).orElse(null);
        }

        if (user == null && req.getEmail() != null && !req.getEmail().isBlank()) {
            user = userRepository.findByEmail(req.getEmail().trim()).orElse(null);
        }

        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("User not found or unauthenticated to update profile"));
        }

        // Apply updates
        if (req.getDisplayName() != null && !req.getDisplayName().isBlank()) {
            user.setDisplayName(req.getDisplayName().trim());
            String[] parts = req.getDisplayName().trim().split("\\s+", 2);
            if (parts.length > 0 && (user.getFirstName() == null || user.getFirstName().isBlank())) {
                user.setFirstName(parts[0]);
            }
            if (parts.length > 1 && (user.getLastName() == null || user.getLastName().isBlank())) {
                user.setLastName(parts[1]);
            }
        }
        if (req.getFirstName() != null && !req.getFirstName().isBlank()) {
            user.setFirstName(req.getFirstName().trim());
        }
        if (req.getLastName() != null && !req.getLastName().isBlank()) {
            user.setLastName(req.getLastName().trim());
        }
        if (req.getUsername() != null && !req.getUsername().isBlank()) {
            String cleanUsername = req.getUsername().trim().toLowerCase();
            if (!cleanUsername.equalsIgnoreCase(user.getUsername())) {
                Optional<UserEntity> existing = userRepository.findByUsername(cleanUsername);
                if (existing.isPresent() && !existing.get().getId().equals(user.getId())) {
                    return ResponseEntity.badRequest().body(ApiResponse.error("Username is already taken by another account."));
                }
                user.setUsername(cleanUsername);
            }
        }
        if (req.getHeadline() != null) {
            user.setHeadline(req.getHeadline().trim());
        }
        if (req.getBio() != null) {
            user.setBio(req.getBio().trim());
        }
        if (req.getSpecializations() != null) {
            user.setSpecializations(req.getSpecializations().trim());
        }
        if (req.getLocation() != null) {
            user.setLocation(req.getLocation().trim());
        }
        if (req.getWebsite() != null) {
            user.setWebsite(req.getWebsite().trim());
        }
        if (req.getLinkedinUrl() != null) {
            user.setLinkedinUrl(req.getLinkedinUrl().trim());
        }
        if (req.getTwitterUrl() != null) {
            user.setTwitterUrl(req.getTwitterUrl().trim());
        }
        if (req.getGithubUrl() != null) {
            user.setGithubUrl(req.getGithubUrl().trim());
        }
        if (req.getAvatarUrl() != null) {
            user.setAvatarUrl(req.getAvatarUrl().trim());
        }
        if (req.getPhone() != null) {
            user.setPhone(req.getPhone().trim());
        }
        if (req.getCountry() != null) {
            user.setCountry(req.getCountry().trim());
        }
        // Role is managed automatically based on holdings (USER / INVESTOR) or company OTP verification (FOUNDER)

        user.setUpdatedAt(Instant.now());
        UserEntity savedUser = userRepository.save(user);
        log.info("Persisted profile update for user {} ({}) to PostgreSQL database", savedUser.getUsername(), savedUser.getId());

        return ResponseEntity.ok(ApiResponse.success(savedUser, "Profile updated successfully in PostgreSQL database."));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        String token = extractToken(request);
        if (token != null) {
            // Delete user's active session from database
            userSessionService.terminateSession(token, request);
        } else {
            UUID userId = getAuthenticatedUserId();
            if (userId != null) {
                // Terminate all sessions for the user if token wasn't directly parseable
                List<UserSessionDto> sessions = userSessionService.getActiveSessions(userId, null);
                for (UserSessionDto s : sessions) {
                    userSessionService.deleteSessionById(s.getId(), userId);
                }
            }
        }

        // Wipe the cookie and security context
        clearAuthCookie(response, request);
        SecurityContextHolder.clearContext();

        return ResponseEntity.ok(ApiResponse.success(null, "Logged out successfully and user session deleted."));
    }

    @GetMapping("/directory")
    public ResponseEntity<ApiResponse<List<java.util.Map<String, Object>>>> getUserDirectory() {
        List<java.util.Map<String, Object>> directory = userRepository.findAll().stream()
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()))
                .filter(u -> u.getPrimaryRole() == null || !"ADMIN".equalsIgnoreCase(u.getPrimaryRole()))
                .map(u -> {
                    String fullName = (u.getDisplayName() != null && !u.getDisplayName().isBlank())
                            ? u.getDisplayName().trim()
                            : ((u.getFirstName() != null ? u.getFirstName() : "") + " " + (u.getLastName() != null ? u.getLastName() : "")).trim();
                    if (fullName.isBlank()) {
                        fullName = u.getUsername() != null ? u.getUsername() : "White Quantex Member";
                    }
                    String uname = (u.getUsername() != null && !u.getUsername().isBlank())
                            ? u.getUsername().trim()
                            : "user_" + u.getId().toString().substring(0, 8);
                    java.util.Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("id", u.getId().toString());
                    item.put("name", fullName);
                    item.put("username", uname);
                    item.put("headline", u.getHeadline() != null ? u.getHeadline() : "");
                    item.put("bio", u.getBio() != null ? u.getBio() : "");
                    item.put("location", u.getLocation() != null ? u.getLocation() : "");
                    List<String> specs = (u.getSpecializations() != null && !u.getSpecializations().isBlank())
                            ? java.util.Arrays.stream(u.getSpecializations().split(","))
                                    .map(String::trim)
                                    .filter(s -> !s.isEmpty())
                                    .toList()
                            : List.of();
                    item.put("specializations", specs);
                    item.put("createdAt", u.getCreatedAt() != null ? u.getCreatedAt().toString() : null);
                    item.put("avatarUrl", u.getAvatarUrl() != null ? u.getAvatarUrl() : "");
                    item.put("role", u.getPrimaryRole() != null ? u.getPrimaryRole() : "USER");
                    item.put("verificationLevel", u.getVerificationLevel() != null ? u.getVerificationLevel() : "NONE");
                    item.put("trustScore", u.getTrustScore() != null ? u.getTrustScore() : 50);
                    return item;
                })
                .toList();
        return ResponseEntity.ok(ApiResponse.success(directory, "User directory retrieved"));
    }

    // =========================================================================
    // Session & Activity Tracking Endpoints
    // =========================================================================

    @GetMapping("/session")
    public ResponseEntity<ApiResponse<UserSessionDto>> getCurrentSession(HttpServletRequest request) {
        String token = extractToken(request);
        if (token == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Unauthenticated: No session token provided"));
        }

        return userSessionService.getCurrentSession(token)
                .map(dto -> ResponseEntity.ok(ApiResponse.success(dto, "Active session retrieved")))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(ApiResponse.error("Session not found or has expired/been deleted")));
    }

    @GetMapping("/sessions")
    public ResponseEntity<ApiResponse<List<UserSessionDto>>> getActiveSessions(HttpServletRequest request) {
        UUID userId = getAuthenticatedUserId();
        String token = extractToken(request);
        if (userId == null && token != null && userSessionService.isSessionActive(token)) {
            userId = jwtTokenService.getUserIdFromToken(token);
        }

        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Authentication required to view sessions"));
        }

        List<UserSessionDto> sessions = userSessionService.getActiveSessions(userId, token);
        return ResponseEntity.ok(ApiResponse.success(sessions, "Active user sessions retrieved"));
    }

    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteSession(
            @PathVariable("id") UUID sessionId,
            HttpServletRequest request
    ) {
        UUID userId = getAuthenticatedUserId();
        String token = extractToken(request);
        if (userId == null && token != null && userSessionService.isSessionActive(token)) {
            userId = jwtTokenService.getUserIdFromToken(token);
        }

        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Authentication required to delete session"));
        }

        boolean deleted = userSessionService.deleteSessionById(sessionId, userId);
        if (deleted) {
            return ResponseEntity.ok(ApiResponse.success(null, "Session terminated and deleted successfully"));
        } else {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("Session not found or unauthorized to delete"));
        }
    }

    @PostMapping("/session/activity")
    public ResponseEntity<ApiResponse<Void>> recordActivity(
            @RequestBody RecordActivityRequest req,
            HttpServletRequest request
    ) {
        UUID userId = getAuthenticatedUserId();
        String token = extractToken(request);
        if (userId == null && token != null && userSessionService.isSessionActive(token)) {
            userId = jwtTokenService.getUserIdFromToken(token);
        }

        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Authentication required to record activity"));
        }

        userSessionService.recordActivity(
                userId,
                token,
                req.getActivityType(),
                req.getActivityName(),
                req.getPath(),
                req.getMetadata(),
                request
        );

        return ResponseEntity.ok(ApiResponse.success(null, "Activity recorded"));
    }

    @GetMapping("/session/activities")
    public ResponseEntity<ApiResponse<List<UserActivityDto>>> getRecentActivities(
            @RequestParam(name = "limit", defaultValue = "20") int limit,
            HttpServletRequest request
    ) {
        UUID userId = getAuthenticatedUserId();
        String token = extractToken(request);
        if (userId == null && token != null && userSessionService.isSessionActive(token)) {
            userId = jwtTokenService.getUserIdFromToken(token);
        }

        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Authentication required to view activities"));
        }

        List<UserActivityDto> activities = userSessionService.getUserActivities(userId, limit);
        return ResponseEntity.ok(ApiResponse.success(activities, "Recent user activities retrieved"));
    }

    private UserEntity getOrCreateDemoUser() {
        return userRepository.findByEmail("demo@whitequantex.com").orElseGet(() -> {
            UserEntity u = UserEntity.builder()
                    .email("demo@whitequantex.com")
                    .passwordHash(passwordEncoder.encode("demo123"))
                    .firstName("Alexander")
                    .lastName("Vance")
                    .displayName("Alexander Vance")
                    .username("demo_investor")
                    .headline("Managing Partner · Quantex Sovereign Capital")
                    .bio("Accredited institutional investor and venture capitalist specializing in AI inference infrastructure, orbital robotics, and quantum computing materials.")
                    .primaryRole("INVESTOR")
                    .accountType("institutional")
                    .verificationLevel("PLATINUM")
                    .kycStatus("APPROVED")
                    .trustScore(98)
                    .isActive(true)
                    .isEmailVerified(true)
                    .build();
            return userRepository.save(u);
        });
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<String>> forgotPassword(@RequestBody ForgotPasswordRequest req) {
        if (req.getEmail() == null || req.getEmail().isBlank()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Email is required."));
        }
        String generatedOtp = generateAndSaveOtp(req.getEmail(), "Password Reset");
        try {
            emailService.sendOtpEmail(req.getEmail().trim(), generatedOtp, "Password Reset");
        } catch (Exception e) {
            log.error("Failed to send OTP email to {}: {}", req.getEmail(), e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Failed to send OTP email. Please check mail configuration."));
        }
        return ResponseEntity.ok(ApiResponse.success("OTP sent from whitequantex@gmail.com to " + req.getEmail().trim(), "OTP sent successfully"));
    }

    @PostMapping("/resend-otp")
    public ResponseEntity<ApiResponse<String>> resendOtp(@RequestBody ForgotPasswordRequest req) {
        if (req.getEmail() == null || req.getEmail().isBlank()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Email is required."));
        }
        String generatedOtp = generateAndSaveOtp(req.getEmail(), "Account Verification");
        try {
            emailService.sendOtpEmail(req.getEmail().trim(), generatedOtp, "Account Verification");
        } catch (Exception e) {
            log.error("Failed to resend OTP email to {}: {}", req.getEmail(), e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ApiResponse.error("Failed to send OTP email. Please check mail configuration."));
        }
        return ResponseEntity.ok(ApiResponse.success("OTP resent from whitequantex@gmail.com to " + req.getEmail().trim(), "OTP resent successfully"));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<ApiResponse<UserEntity>> verifyOtp(@RequestBody VerifyOtpRequest req) {
        String email = req.getEmail() != null ? req.getEmail().trim().toLowerCase() : "";
        String otpInput = req.getOtp() != null ? req.getOtp().trim() : "";

        Optional<OtpVerificationEntity> otpOpt = otpVerificationRepository
                .findTopByEmailAndVerifiedFalseOrderByCreatedAtDesc(email);

        if (otpOpt.isEmpty()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("No active OTP found. Please request a new code."));
        }

        OtpVerificationEntity otpEntity = otpOpt.get();
        if (otpEntity.getExpiresAt().isBefore(LocalDateTime.now())) {
            return ResponseEntity.badRequest().body(ApiResponse.error("OTP has expired (valid for 1 minute). Please request a new code."));
        }

        if (!MessageDigest.isEqual(
                otpEntity.getOtpCode().getBytes(StandardCharsets.UTF_8),
                otpInput.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Invalid OTP. Please check the code and try again."));
        }

        otpEntity.setVerified(true);
        otpVerificationRepository.save(otpEntity);

        UserEntity user = userRepository.findByEmail(email).orElse(null);
        if (user != null) {
            user.setIsEmailVerified(true);
            userRepository.save(user);
            return ResponseEntity.ok(ApiResponse.success(user, "Email address verified successfully. Individual KYC verification is required to invest."));
        }

        return ResponseEntity.ok(ApiResponse.success(null, "OTP verified successfully."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@RequestBody Map<String, String> payload) {
        String email = payload.get("email") != null ? payload.get("email").trim().toLowerCase() : "";
        String newPassword = payload.get("newPassword");

        if (email.isBlank() || newPassword == null || newPassword.length() < 6) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Valid email and password (min 6 characters) are required."));
        }

        Optional<OtpVerificationEntity> verifiedOtpOpt = otpVerificationRepository
                .findTopByEmailAndPurposeAndVerifiedTrueOrderByCreatedAtDesc(email, "Password Reset");
        if (verifiedOtpOpt.isEmpty() ||
                verifiedOtpOpt.get().getCreatedAt().isBefore(LocalDateTime.now().minusMinutes(10))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("Please verify your password reset OTP before setting a new password."));
        }

        UserEntity user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Unable to reset password for this account."));
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        otpVerificationRepository.delete(verifiedOtpOpt.get());
        return ResponseEntity.ok(ApiResponse.success(null, "Password reset successfully."));
    }

    @PostMapping("/verify-email")
    public ResponseEntity<ApiResponse<UserEntity>> verifyEmail(@RequestBody Map<String, String> payload) {
        String email = payload.get("email");
        if (email == null || email.isBlank()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Email is required."));
        }
        UserEntity user = userRepository.findByEmail(email.trim().toLowerCase()).orElse(null);
        if (user != null) {
            user.setIsEmailVerified(true);
            userRepository.save(user);
            return ResponseEntity.ok(ApiResponse.success(user, "Email verified successfully. Note: KYC identity verification must still be completed before investing."));
        }
        return ResponseEntity.badRequest().body(ApiResponse.error("User not found for email verification."));
    }

    @Data
    public static class RegisterRequest {
        private String name;
        private String firstName;
        private String lastName;
        private String email;
        private String password;
        private String role;
        private Integer age;
        private String occupation;
        private String dateOfBirth;
        private String gender;
        private String city;
        private String state;
        private String country;
    }

    @Data
    public static class LoginRequest {
        private String email;
        private String password;
    }

    @Data
    public static class ForgotPasswordRequest {
        private String email;
    }

    @Data
    public static class VerifyOtpRequest {
        private String email;
        private String otp;
    }
}
