package com.broker.gtt.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    @Bean
    public WebClient orderWebClient(GttConfig config) {
        return WebClient.builder()
                .baseUrl(config.getOrderServiceUrl())
                .build();
    }

    @Bean
    public WebClient walletWebClient(GttConfig config) {
        return WebClient.builder()
                .baseUrl(config.getWalletServiceUrl())
                .build();
    }
}
