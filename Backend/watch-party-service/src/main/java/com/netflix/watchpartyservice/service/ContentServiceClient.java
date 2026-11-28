package com.netflix.watchpartyservice.service;

import com.netflix.watchpartyservice.config.PartyProperties;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

@Component
public class ContentServiceClient implements MovieClient {

    private final RestClient client;

    public ContentServiceClient(PartyProperties props) {
        JdkClientHttpRequestFactory factory =
                new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.client = RestClient.builder().baseUrl(props.contentServiceUrl()).requestFactory(factory).build();
    }

    @Override
    public void requireReady(String movieId) {
        Map<String, Object> movie;
        try {
            movie = client.get().uri("/api/v1/movies/{id}", movieId).retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {});
        } catch (HttpClientErrorException.NotFound e) {
            throw new PartyException(404, "Movie not found");
        } catch (RestClientException e) {
            throw new PartyException(502, "Content service is unavailable");
        }
        if (movie == null || !"READY".equals(String.valueOf(movie.get("videoStatus")))) {
            throw new PartyException(409, "This movie is not ready to stream yet");
        }
    }
}
