package com.broker.order.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "broker")
@Getter
@Setter
public class BrokerConfig {

    private String walletServiceUrl;
    private String gttServiceUrl;
    private Outbox outbox = new Outbox();
    private int marketOrderBufferPercent = 5;

    @Getter
    @Setter
    public static class Outbox {
        private int pollIntervalMs = 500;
        private int batchSize = 50;
    }
}
