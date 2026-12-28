package com.reviewlens;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@SpringBootApplication
public class ReviewLensApplication {
    public static void main(String[] args) {
        SpringApplication.run(ReviewLensApplication.class, args);
    }

    @Bean
    RestClient restClient() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(90_000);
        return RestClient.builder().requestFactory(factory).build();
    }
}
