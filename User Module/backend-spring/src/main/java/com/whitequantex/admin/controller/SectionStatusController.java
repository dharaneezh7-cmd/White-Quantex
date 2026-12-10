package com.whitequantex.admin.controller;

import com.whitequantex.admin.entity.PlatformSectionControlEntity;
import com.whitequantex.admin.repository.PlatformSectionControlRepository;
import com.whitequantex.common.ApiResponse;
import com.whitequantex.users.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/sections")
@RequiredArgsConstructor
public class SectionStatusController {

    private static final List<String> SECTION_ORDER = List.of("explore", "venture", "market", "holding", "community");

    private final PlatformSectionControlRepository sectionControlRepository;
    private final UserRepository userRepository;

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPublicSectionStatus(
            @RequestParam(required = false) UUID userId,
            @RequestHeader(value = "X-WQ-User-Id", required = false) String userIdHeader
    ) {
        List<PlatformSectionControlEntity> all = sectionControlRepository.findAll();
        Map<String, PlatformSectionControlEntity> byKey = new LinkedHashMap<>();
        for (PlatformSectionControlEntity entity : all) {
            byKey.put(entity.getSectionKey(), entity);
        }

        Map<String, Boolean> sections = new LinkedHashMap<>();
        for (String key : SECTION_ORDER) {
            PlatformSectionControlEntity entity = byKey.get(key);
            sections.put(key, entity == null || Boolean.TRUE.equals(entity.getEnabled()));
        }

        UUID effectiveUserId = userId;
        if (effectiveUserId == null && userIdHeader != null && !userIdHeader.isBlank()) {
            try {
                effectiveUserId = UUID.fromString(userIdHeader.trim());
            } catch (Exception ignored) {}
        }
        if (effectiveUserId == null) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof UUID principalId) {
                effectiveUserId = principalId;
            }
        }

        boolean userBanned = effectiveUserId != null && userRepository.findById(effectiveUserId)
                .map(u -> Boolean.FALSE.equals(u.getIsActive()))
                .orElse(false);

        return ResponseEntity.ok(ApiResponse.success(
                Map.of("sections", sections, "userBanned", userBanned),
                "Platform section availability retrieved"
        ));
    }
}
