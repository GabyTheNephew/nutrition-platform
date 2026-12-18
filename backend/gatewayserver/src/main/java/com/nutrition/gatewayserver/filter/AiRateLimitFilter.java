package com.nutrition.gatewayserver.filter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class AiRateLimitFilter implements GlobalFilter, Ordered {

    private static final long CLEANUP_INTERVAL_SECONDS = 60;

    private final int aiMaxRequests;
    private final int generalMaxRequests;
    private final long windowSeconds;
    private final Clock clock;

    private final Map<String, Deque<Instant>> requestLogs = new ConcurrentHashMap<>();
    private final AtomicLong nextCleanupEpoch = new AtomicLong(0);

    @Autowired
    public AiRateLimitFilter(
            @Value("${app.rate-limit.ai.max-requests:5}") int aiMaxRequests,
            @Value("${app.rate-limit.general.max-requests:60}") int generalMaxRequests,
            @Value("${app.rate-limit.window-seconds:60}") long windowSeconds) {
        this(aiMaxRequests, generalMaxRequests, windowSeconds, Clock.systemUTC());
    }

    AiRateLimitFilter(int aiMaxRequests, int generalMaxRequests, long windowSeconds, Clock clock) {
        this.aiMaxRequests = aiMaxRequests;
        this.generalMaxRequests = generalMaxRequests;
        this.windowSeconds = windowSeconds;
        this.clock = clock;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (exchange.getRequest().getMethod() == HttpMethod.OPTIONS
                || !(path.equals("/api") || path.startsWith("/api/"))) {
            return chain.filter(exchange);
        }

        boolean isAiEndpoint = path.equals("/api/ai") || path.startsWith("/api/ai/");
        int maxRequests = isAiEndpoint ? aiMaxRequests : generalMaxRequests;
        String bucketPrefix = isAiEndpoint ? "ai:" : "api:";

        return exchange.getPrincipal()
                .map(Principal::getName)
                .filter(name -> !name.isBlank())
                .switchIfEmpty(Mono.fromSupplier(() -> resolveClientIp(exchange)))
                .flatMap(identity -> {
                    RateLimitDecision decision = evaluate(bucketPrefix + identity, maxRequests);
                    if (decision.allowed()) {
                        exchange.getResponse().getHeaders()
                                .set("X-RateLimit-Limit", String.valueOf(maxRequests));
                        exchange.getResponse().getHeaders()
                                .set("X-RateLimit-Remaining", String.valueOf(decision.remaining()));
                        return chain.filter(exchange);
                    }
                    return rejectTooManyRequests(
                            exchange, isAiEndpoint, maxRequests, decision.retryAfterSeconds()
                    );
                });
    }

    private RateLimitDecision evaluate(String key, int maxRequests) {
        Instant now = clock.instant();
        Instant cutoff = now.minusSeconds(windowSeconds);
        RateLimitDecision[] result = new RateLimitDecision[1];

        requestLogs.compute(key, (k, timestamps) -> {
            if (timestamps == null) {
                timestamps = new ArrayDeque<>();
            }
            while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                Instant oldest = timestamps.peekFirst();
                long waitMillis = Duration.between(now, oldest.plusSeconds(windowSeconds)).toMillis();
                long retryAfter = Math.max(1L, (waitMillis + 999L) / 1000L);
                result[0] = new RateLimitDecision(false, 0, retryAfter);
                return timestamps;
            }
            timestamps.addLast(now);
            int remaining = Math.max(0, maxRequests - timestamps.size());
            result[0] = new RateLimitDecision(true, remaining, 0L);
            return timestamps;
        });

        maybeCleanup(now);
        return result[0];
    }

    private void maybeCleanup(Instant now) {
        long nowSec = now.getEpochSecond();
        long scheduled = nextCleanupEpoch.get();
        if (nowSec < scheduled
                || !nextCleanupEpoch.compareAndSet(scheduled, nowSec + CLEANUP_INTERVAL_SECONDS)) {
            return;
        }
        Instant cutoff = now.minusSeconds(windowSeconds);
        for (String key : requestLogs.keySet()) {
            requestLogs.computeIfPresent(key, (k, timestamps) -> {
                while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(cutoff)) {
                    timestamps.pollFirst();
                }
                return timestamps.isEmpty() ? null : timestamps;
            });
        }
    }

    private String resolveClientIp(ServerWebExchange exchange) {
        String cfIp = exchange.getRequest().getHeaders().getFirst("CF-Connecting-IP");
        if (cfIp != null && !cfIp.isBlank()) {
            return cfIp.trim();
        }
        String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        var remoteAddress = exchange.getRequest().getRemoteAddress();
        return remoteAddress != null ? remoteAddress.getAddress().getHostAddress() : "unknown";
    }

    private Mono<Void> rejectTooManyRequests(
            ServerWebExchange exchange,
            boolean isAiEndpoint,
            int maxRequests,
            long retryAfterSeconds) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set("Retry-After", String.valueOf(retryAfterSeconds));
        response.getHeaders().set("X-RateLimit-Limit", String.valueOf(maxRequests));
        response.getHeaders().set("X-RateLimit-Remaining", "0");

        String message = isAiEndpoint
                ? "Too many AI recipe requests. Please wait before trying again."
                : "Too many requests. Please slow down and try again shortly.";
        String json = String.format(
                "{\"status\":429,\"message\":\"%s\",\"retryAfterSeconds\":%d}",
                message, retryAfterSeconds
        );

        DataBuffer buffer = response.bufferFactory().wrap(json.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return 0;
    }

    private record RateLimitDecision(boolean allowed, int remaining, long retryAfterSeconds) {}
}