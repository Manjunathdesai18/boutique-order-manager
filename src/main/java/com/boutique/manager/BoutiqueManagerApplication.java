package com.boutique.manager;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BoutiqueManagerApplication {

    public static void main(String[] args) {
        SpringApplication.run(BoutiqueManagerApplication.class, args);
    }
}
