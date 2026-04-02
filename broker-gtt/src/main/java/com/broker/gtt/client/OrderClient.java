package com.broker.gtt.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
public class OrderClient {

    private final WebClient webClient;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    public OrderClient(@Qualifier("orderWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    /**
     * Place order via broker-order service on behalf of a user.
     * Sets X-User-Id header so broker-order knows which user.
     */
    public Map<?, ?> placeOrder(UUID userId, String ticker, String side,
                                String orderType, Long limitPrice, long qty) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ticker", ticker);
        body.put("side", side);
        body.put("orderType", orderType);
        if (limitPrice != null) {
            body.put("price", limitPrice);
        }
        body.put("qty", qty);

        try {
            return webClient.post()
                    .uri("/api/orders")
                    .header("X-User-Id", userId.toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(TIMEOUT);
        } catch (WebClientRequestException e) {
            log.warn("Order service unreachable: {}", e.getMessage());
            throw new OrderServiceException("Order service is offline", e);
        } catch (WebClientResponseException e) {
            log.error("Order placement failed: status={} body={}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new OrderServiceException("Order placement failed: " + e.getResponseBodyAsString(), e);
        }
    }

    public static class OrderServiceException extends RuntimeException {
        public OrderServiceException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
