package com.aegisai.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class AegisAiApplication {

    public static void main(String[] args) {
        SpringApplication.run(AegisAiApplication.class, args);
        System.out.println("=================================================");
        System.out.println(" AegisAI Spring Boot Gateway Successfully Booted ");
        System.out.println(" Running local H2 on memory jdbc:h2:mem:aegis_db ");
        System.out.println(" REST Controllers binding active on port 8080    ");
        System.out.println("=================================================");
    }
}
