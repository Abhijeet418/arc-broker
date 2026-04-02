package com.broker.order.client;

import com.broker.order.config.ExchangeConfig;
import com.broker.order.dto.ExchangeApiResponse;
import com.broker.order.dto.ExchangeOrderResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
public class ExchangeClient {

    private final WebClient webClient;
    private final Duration timeout;

    private static final ParameterizedTypeReference<ExchangeApiResponse<ExchangeOrderResponse>> ORDER_RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {};

    public ExchangeClient(@Qualifier("exchangeWebClient") WebClient webClient,
                           ExchangeConfig config) {
        this.webClient = webClient;
        this.timeout = Duration.ofMillis(config.getTimeoutMs());
    }

    /**
     * POST /orders — place order on exchange.
     */
    public ExchangeApiResponse<ExchangeOrderResponse> placeOrder(String clientOrderId,
                                                                   String ticker,
                                                                   String side,
                                                                   String type,
                                                                   Long price,
                                                                   long qty,
                                                                   String traderId) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("clientOrderId", clientOrderId);
        body.put("ticker", ticker);
        body.put("side", side);
        body.put("type", type);
        if (price != null) {
            body.put("price", price);
        }
        body.put("qty", qty);
        body.put("traderId", traderId);

        try {
            return webClient.post()
                    .uri("/orders")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(ORDER_RESPONSE_TYPE)
                    .block(timeout);
        } catch (WebClientRequestException e) {
            log.warn("Exchange unreachable (EC2 likely offline): {}", e.getMessage());
            throw new ExchangeUnavailableException("Exchange is offline — market may be closed", e);
        } catch (WebClientResponseException e) {
            log.error("Exchange placeOrder failed: status={} body={}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new ExchangeException("Exchange rejected order: " + e.getResponseBodyAsString(), e);
        }
    }

    /**
     * DELETE /orders/{orderId} — cancel order on exchange.
     */
    public ExchangeApiResponse<ExchangeOrderResponse> cancelOrder(UUID exchangeOrderId) {
        try {
            return webClient.delete()
                    .uri("/orders/{orderId}", exchangeOrderId)
                    .retrieve()
                    .bodyToMono(ORDER_RESPONSE_TYPE)
                    .block(timeout);
        } catch (WebClientRequestException e) {
            log.warn("Exchange unreachable on cancel (EC2 likely offline): {}", e.getMessage());
            throw new ExchangeUnavailableException("Exchange is offline — market may be closed", e);
        } catch (WebClientResponseException e) {
            log.error("Exchange cancelOrder failed: id={} status={} body={}",
                    exchangeOrderId, e.getStatusCode(), e.getResponseBodyAsString());
            throw new ExchangeException("Exchange cancel failed: " + e.getResponseBodyAsString(), e);
        }
    }

    /**
     * GET /orders/{orderId} — poll order status from exchange.
     */
    public ExchangeApiResponse<ExchangeOrderResponse> getOrder(UUID exchangeOrderId) {
        try {
            return webClient.get()
                    .uri("/orders/{orderId}", exchangeOrderId)
                    .retrieve()
                    .bodyToMono(ORDER_RESPONSE_TYPE)
                    .block(timeout);
        } catch (WebClientRequestException e) {
            log.warn("Exchange unreachable on getOrder (EC2 likely offline): {}", e.getMessage());
            throw new ExchangeUnavailableException("Exchange is offline — market may be closed", e);
        } catch (WebClientResponseException e) {
            log.error("Exchange getOrder failed: id={} status={}", exchangeOrderId, e.getStatusCode());
            throw new ExchangeException("Exchange getOrder failed: " + e.getResponseBodyAsString(), e);
        }
    }

    /**
     * GET /orders/client/{clientOrderId} — look up order by client order ID.
     * Used for ghost order recovery when the place response was lost.
     */
    public ExchangeApiResponse<ExchangeOrderResponse> getOrderByClientId(String clientOrderId) {
        try {
            return webClient.get()
                    .uri("/orders/client/{clientOrderId}", clientOrderId)
                    .retrieve()
                    .bodyToMono(ORDER_RESPONSE_TYPE)
                    .block(timeout);
        } catch (WebClientRequestException e) {
            log.warn("Exchange unreachable on getOrderByClientId: {}", e.getMessage());
            throw new ExchangeUnavailableException("Exchange is offline", e);
        } catch (WebClientResponseException.NotFound e) {
            // Order was genuinely not placed
            return null;
        } catch (WebClientResponseException e) {
            log.error("Exchange getOrderByClientId failed: clientOrderId={} status={}",
                    clientOrderId, e.getStatusCode());
            throw new ExchangeException("Exchange getOrderByClientId failed: " + e.getResponseBodyAsString(), e);
        }
    }

    public static class ExchangeException extends RuntimeException {
        public ExchangeException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static class ExchangeUnavailableException extends RuntimeException {
        public ExchangeUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
