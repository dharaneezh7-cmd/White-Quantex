package com.whitequantex.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Lightweight keep-alive ping to the Node.js companion backend so both Render
 * services stay warm while running in production.
 * Disabled locally; enabled via app.keep-alive.enabled=true (see application-prod.yml).
 */
@Component
@ConditionalOnProperty(name = "app.keep-alive.enabled", havingValue = "true")
@Slf4j
public class KeepAliveScheduler {

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${app.keep-alive.node-url:}")
    private String nodeUrl;

    @Scheduled(
            initialDelayString = "${app.keep-alive.initial-delay-ms:60000}",
            fixedDelayString = "${app.keep-alive.interval-ms:600000}"
    )
    public void pingNodeBackend() {
        if (nodeUrl == null || nodeUrl.isBlank()) {
            return;
        }
        String base = nodeUrl.trim().replaceAll("/+$", "");
        String target = base + "/api/health";
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(target))
                    .timeout(Duration.ofSeconds(15))
                    .GET()
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            log.info("[KeepAlive] Pinged {} -> HTTP {}", target, response.statusCode());
        } catch (Exception e) {
            log.warn("[KeepAlive] Ping to {} failed: {}", target, e.getMessage());
        }
    }
}
