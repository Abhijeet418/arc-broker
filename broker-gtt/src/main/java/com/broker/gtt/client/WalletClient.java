package com.broker.gtt.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
public class WalletClient {

    private final WebClient webClient;
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    public WalletClient(@Qualifier("walletWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    public void lockFunds(UUID userId, UUID referenceId, long amount, String description) {
        try {
            webClient.post()
                    .uri("/internal/wallet/lock")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of(
                            "userId", userId,
                            "orderId", referenceId,
                            "amount", amount,
                            "description", description
                    ))
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(TIMEOUT);
        } catch (WebClientResponseException e) {
            log.error("Wallet lock failed: userId={} amount={} status={}", userId, amount, e.getStatusCode());
            throw new WalletException("Wallet lock failed: " + e.getResponseBodyAsString(), e);
        }
    }

    public void unlockFunds(UUID userId, UUID referenceId, long amount, String description) {
        try {
            webClient.post()
                    .uri("/internal/wallet/unlock")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of(
                            "userId", userId,
                            "orderId", referenceId,
                            "amount", amount,
                            "description", description
                    ))
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(TIMEOUT);
        } catch (WebClientResponseException e) {
            log.error("Wallet unlock failed: userId={} amount={} status={}", userId, amount, e.getStatusCode());
            throw new WalletException("Wallet unlock failed: " + e.getResponseBodyAsString(), e);
        }
    }

    public static class WalletException extends RuntimeException {
        public WalletException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
