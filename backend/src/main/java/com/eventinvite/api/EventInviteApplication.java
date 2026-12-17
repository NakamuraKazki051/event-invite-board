package com.eventinvite.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class EventInviteApplication {
    public static void main(String[] args) {
        SpringApplication.run(EventInviteApplication.class, args);
    }
}
