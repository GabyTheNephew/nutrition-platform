package com.nutrition.gatewayserver.filter;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AiRateLimitFilterTest {

    private static final Instant START = Instant.parse("2026-12-18T19:00:00Z");

    @Test
    void allowsFiveAiRequestsAndBlocksSixthWith429AndRetryAfter() {
        MutableClock clock = new MutableClock(START);
        AiRateLimitFilter filter = new AiRateLimitFilter(5, 60, 60, clock);
        AtomicInteger forwarded = new AtomicInteger();
        GatewayFilterChain chain = exchange -> {
            forwarded.incrementAndGet();
            return Mono.empty();
        };

        for (int i = 0; i < 5; i++) {
            ServerWebExchange exchange = exchangeFor("/api/ai/generate-recipes", "auth0|user-1", null);
            filter.filter(exchange, chain).block();
            assertNull(exchange.getResponse().getStatusCode());
            assertEquals("5", exchange.getResponse().getHeaders().getFirst("X-RateLimit-Limit"));
            assertEquals(String.valueOf(4 - i), exchange.getResponse().getHeaders().getFirst("X-RateLimit-Remaining"));
        }

        ServerWebExchange blocked = exchangeFor("/api/ai/generate-recipes", "auth0|user-1", null);
        filter.filter(blocked, chain).block();

        assertEquals(5, forwarded.get());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getResponse().getStatusCode());
        assertEquals("0", blocked.getResponse().getHeaders().getFirst("X-RateLimit-Remaining"));
        assertEquals("60", blocked.getResponse().getHeaders().getFirst("Retry-After"));
    }

    @Test
    void updatesRetryAfterAndResetsAfterWindowExpires() {
        MutableClock clock = new MutableClock(START);
        AiRateLimitFilter filter = new AiRateLimitFilter(5, 60, 60, clock);
        GatewayFilterChain chain = exchange -> Mono.empty();

        for (int i = 0; i < 5; i++) {
            filter.filter(exchangeFor("/api/ai/ping", "auth0|user-1", null), chain).block();
        }

        clock.advanceSeconds(20);
        ServerWebExchange stillBlocked = exchangeFor("/api/ai/ping", "auth0|user-1", null);
        filter.filter(stillBlocked, chain).block();
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, stillBlocked.getResponse().getStatusCode());
        assertEquals("40", stillBlocked.getResponse().getHeaders().getFirst("Retry-After"));

        clock.advanceSeconds(41);
        ServerWebExchange allowedAgain = exchangeFor("/api/ai/ping", "auth0|user-1", null);
        filter.filter(allowedAgain, chain).block();
        assertNull(allowedAgain.getResponse().getStatusCode());
        assertEquals("4", allowedAgain.getResponse().getHeaders().getFirst("X-RateLimit-Remaining"));
    }

    @Test
    void isolatesBucketsPerUserAndSeparatesAiFromGeneralApi() {
        MutableClock clock = new MutableClock(START);
        AiRateLimitFilter filter = new AiRateLimitFilter(5, 60, 60, clock);
        GatewayFilterChain chain = exchange -> Mono.empty();

        for (int i = 0; i < 5; i++) {
            filter.filter(exchangeFor("/api/ai/generate-recipes", "auth0|user-1", null), chain).block();
        }

        ServerWebExchange otherUser = exchangeFor("/api/ai/generate-recipes", "auth0|user-2", null);
        filter.filter(otherUser, chain).block();
        assertNull(otherUser.getResponse().getStatusCode());
        assertEquals("4", otherUser.getResponse().getHeaders().getFirst("X-RateLimit-Remaining"));

        ServerWebExchange generalEndpoint = exchangeFor("/api/foods", "auth0|user-1", null);
        filter.filter(generalEndpoint, chain).block();
        assertNull(generalEndpoint.getResponse().getStatusCode());
        assertEquals("60", generalEndpoint.getResponse().getHeaders().getFirst("X-RateLimit-Limit"));
        assertEquals("59", generalEndpoint.getResponse().getHeaders().getFirst("X-RateLimit-Remaining"));
    }

    @Test
    void skipsOptionsPreflightAndNonApiRoutes() {
        MutableClock clock = new MutableClock(START);
        AiRateLimitFilter filter = new AiRateLimitFilter(1, 1, 60, clock);
        AtomicInteger forwarded = new AtomicInteger();
        GatewayFilterChain chain = exchange -> {
            forwarded.incrementAndGet();
            return Mono.empty();
        };

        ServerWebExchange preflight = MockServerWebExchange.from(
                MockServerHttpRequest.options("/api/ai/generate-recipes").build()
        );
        ServerWebExchange health = MockServerWebExchange.from(
                MockServerHttpRequest.get("/actuator/health").build()
        );

        filter.filter(preflight, chain).block();
        filter.filter(health, chain).block();

        assertEquals(2, forwarded.get());
        assertNull(preflight.getResponse().getHeaders().getFirst("X-RateLimit-Limit"));
        assertNull(health.getResponse().getHeaders().getFirst("X-RateLimit-Limit"));
    }

    @Test
    void fallsBackToCfConnectingIpWhenPrincipalIsMissing() {
        MutableClock clock = new MutableClock(START);
        AiRateLimitFilter filter = new AiRateLimitFilter(1, 60, 60, clock);
        GatewayFilterChain chain = exchange -> Mono.empty();

        ServerWebExchange first = exchangeFor("/api/ai/ping", null, "198.51.100.10");
        ServerWebExchange secondSameIp = exchangeFor("/api/ai/ping", null, "198.51.100.10");
        ServerWebExchange otherIp = exchangeFor("/api/ai/ping", null, "198.51.100.20");

        filter.filter(first, chain).block();
        filter.filter(secondSameIp, chain).block();
        filter.filter(otherIp, chain).block();

        assertNull(first.getResponse().getStatusCode());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, secondSameIp.getResponse().getStatusCode());
        assertNull(otherIp.getResponse().getStatusCode());
    }

    private ServerWebExchange exchangeFor(String path, String userId, String cfIp) {
        var reqBuilder = MockServerHttpRequest.get(path);
        if (cfIp != null) {
            reqBuilder.header("CF-Connecting-IP", cfIp);
        }
        MockServerWebExchange exchange = MockServerWebExchange.from(reqBuilder.build());
        if (userId != null) {
            Principal principal = () -> userId;
            return exchange.mutate().principal(Mono.just(principal)).build();
        }
        return exchange;
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}