package com.broker.gtt;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BrokerGttApplication {

    public static void main(String[] args) {
        SpringApplication.run(BrokerGttApplication.class, args);
    }
}
