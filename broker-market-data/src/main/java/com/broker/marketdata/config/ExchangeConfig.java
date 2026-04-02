package com.broker.marketdata.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "exchange")
@Getter
@Setter
public class ExchangeConfig {

    private String baseUrl;
    private String apiKey;
    private Sse sse = new Sse();

    @Getter
    @Setter
    public static class Sse {
        private long reconnectDelayMs = 5000;
        private long maxReconnectDelayMs = 60000;
    }
}
