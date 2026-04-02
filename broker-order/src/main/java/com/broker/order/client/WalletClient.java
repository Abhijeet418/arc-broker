package com.broker.order.client;

import com.broker.order.dto.WalletLockRequest;
import com.broker.order.dto.WalletUnlockRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.Map;

@Slf4j
@Component
public class WalletClient {

    private final WebClient webClient;
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    public WalletClient(@Qualifier("walletWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    /**
     * Lock funds in user's wallet before placing a BUY order.
     * Throws WalletException if wallet rejects (insufficient balance, etc).
     */
    public void lockFunds(WalletLockRequest request) {
        try {
            webClient.post()
                    .uri("/internal/wallet/lock")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(TIMEOUT);
        } catch (WebClientResponseException e) {
            log.error("Wallet lock failed: userId={} amount={} status={} body={}",
                    request.getUserId(), request.getAmount(), e.getStatusCode(), e.getResponseBodyAsString());
            throw new WalletException("Wallet lock failed: " + e.getResponseBodyAsString(), e);
        }
    }

    /**
     * Unlock funds in user's wallet (compensating action on order rejection/cancellation).
     */
    public void unlockFunds(WalletUnlockRequest request) {
        try {
            webClient.post()
                    .uri("/internal/wallet/unlock")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block(TIMEOUT);
        } catch (WebClientResponseException e) {
            log.error("Wallet unlock failed: userId={} amount={} status={} body={}",
                    request.getUserId(), request.getAmount(), e.getStatusCode(), e.getResponseBodyAsString());
            throw new WalletException("Wallet unlock failed: " + e.getResponseBodyAsString(), e);
        }
    }

    public static class WalletException extends RuntimeException {
        public WalletException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
