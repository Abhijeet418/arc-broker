package com.broker.gateway.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "gateway")
@Getter
@Setter
public class BrokerGatewayProperties {

    private List<String> publicPaths = List.of("/auth/**", "/webhook/**", "/ws/**");
}
