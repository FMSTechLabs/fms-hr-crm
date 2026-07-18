package com.fms.hr_crm.gateway;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Lightweight reverse proxy — forwards requests to downstream services based on path prefix.
 * Routes are defined in application.yaml under gateway.routes.
 */
@Configuration
@Slf4j
public class ProxyRouter {

    @Bean
    @ConfigurationProperties(prefix = "gateway")
    public GatewayProperties gatewayProperties() {
        return new GatewayProperties();
    }

    @Bean
    public WebClient webClient() {
        return WebClient.builder().build();
    }

    @Bean
    public RouterFunction<ServerResponse> proxyRoutes(GatewayProperties props, WebClient webClient) {
        log.info("Gateway loaded {} routes: {}", props.getRoutes().size(), props.getRoutes().keySet());
        // Sort by prefix length descending so longer prefixes match first (e.g. /api/calls before /api)
        var sortedRoutes = new TreeMap<String, String>((a, b) -> {
            int cmp = Integer.compare(b.length(), a.length());
            return cmp != 0 ? cmp : a.compareTo(b);
        });
        sortedRoutes.putAll(props.getRoutes());

        return RouterFunctions.route()
            .route(request -> matchesAnyPrefix(request, sortedRoutes), req -> proxy(req, webClient, sortedRoutes))
            .build();
    }

    private boolean matchesAnyPrefix(ServerRequest req, Map<String, String> routes) {
        var path = req.path();
        return routes.keySet().stream().anyMatch(path::startsWith);
    }

    private Mono<ServerResponse> proxy(ServerRequest req, WebClient webClient, Map<String, String> routes) {
        var path = req.path();
        var targetBase = routes.entrySet().stream()
            .filter(e -> path.startsWith(e.getKey()))
            .findFirst()
            .map(Map.Entry::getValue)
            .orElseThrow();

        var query = req.uri().getRawQuery();
        var targetUri = URI.create(targetBase + path + (query != null ? "?" + query : ""));

        log.debug("Proxying {} {} → {}", req.method(), path, targetUri);

        // Use raw DataBuffer flux — avoids codec hang in Tomcat+WebFlux mode
        var rawBody = req.exchange().getRequest().getBody();

        return webClient.method(req.method())
            .uri(targetUri)
            .headers(headers -> {
                headers.addAll(req.headers().asHttpHeaders());
                headers.remove("Host");
            })
            .body(BodyInserters.fromDataBuffers(rawBody))
            .exchangeToMono(clientResponse -> {
                log.debug("Upstream {} {} → {}", req.method(), targetUri, clientResponse.statusCode());
                var status = clientResponse.statusCode();
                var upstreamHeaders = clientResponse.headers().asHttpHeaders();
                var contentType = upstreamHeaders.getContentType();
                // Buffer the full body as bytes — avoids DataBuffer reference-count release issues
                return clientResponse.bodyToMono(byte[].class)
                    .defaultIfEmpty(new byte[0])
                    .flatMap(body -> {
                        var builder = ServerResponse.status(status)
                            .headers(h -> {
                                h.addAll(upstreamHeaders);
                                h.remove("Transfer-Encoding");
                                h.remove("Connection");
                                h.setContentLength(body.length);
                            });
                        // Explicit contentType so bodyValue(byte[]) doesn't override with octet-stream
                        if (contentType != null) {
                            builder = builder.contentType(contentType);
                        }
                        return body.length > 0 ? builder.bodyValue(body) : builder.build();
                    });
            })
            .timeout(Duration.ofSeconds(30), Mono.defer(() -> {
                log.warn("Upstream timeout for {} {}", req.method(), targetUri);
                return ServerResponse.status(504).build();
            }));
    }

    @Setter
    @Getter
    public static class GatewayProperties {
        private Map<String, String> routes = new LinkedHashMap<>();

    }
}
