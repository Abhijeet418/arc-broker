package com.broker.gtt.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "broker")
@Getter
@Setter
public class GttConfig {

    private String orderServiceUrl;
    private String walletServiceUrl;
}
