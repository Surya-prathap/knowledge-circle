package com.knowledgecircle;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the Knowledge Circle backend.
 * SpringApplication starts the embedded Tomcat server.
 */
@SpringBootApplication
public class KnowledgeCircleApplication {

    public static void main(String[] args) {
        SpringApplication.run(KnowledgeCircleApplication.class, args);
    }
}
