package com.broker.order.config;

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
    private int timeoutMs = 5000;
}
