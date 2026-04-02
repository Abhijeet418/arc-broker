package com.broker.order;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BrokerOrderApplication {

    public static void main(String[] args) {
        SpringApplication.run(BrokerOrderApplication.class, args);
    }
}
