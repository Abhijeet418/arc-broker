package com.broker.order.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    @Bean
    public WebClient exchangeWebClient(ExchangeConfig config) {
        return WebClient.builder()
                .baseUrl(config.getBaseUrl())
                .defaultHeader("X-API-KEY", config.getApiKey())
                .build();
    }

    @Bean
    public WebClient walletWebClient(BrokerConfig config) {
        return WebClient.builder()
                .baseUrl(config.getWalletServiceUrl())
                .build();
    }

    @Bean
    public WebClient gttWebClient(BrokerConfig config) {
        return WebClient.builder()
                .baseUrl(config.getGttServiceUrl())
                .build();
    }
}
