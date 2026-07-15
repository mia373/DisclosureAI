package com.disclosureai.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * WebClient for SEC EDGAR requests. Ships a mandatory declared User-Agent
 * (SEC's fair-access policy blocks anonymous/no-UA requests entirely) from
 * day one. The rate limiter itself is deferred until multi-company ingestion
 * is real (Engineering Decision 4) — retry/backoff is a separate, NOT
 * deferred concern and belongs on individual calls in the edgar/financials/
 * narrative packages, not here.
 */
@Configuration
public class EdgarWebClientConfig {

    @Bean
    public WebClient edgarWebClient(
            @Value("${disclosureai.edgar.user-agent}") String userAgent) {
        return WebClient.builder()
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .build();
    }
}
