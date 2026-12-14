package com.twistercambodia.karasbackend.storage.config;

import io.minio.MinioClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MinioConfig {
    @Value("${minio.url}")
    private String url;

    @Value("${minio.access.key}")
    private String accessKey;

    @Value("${minio.access.secret}")
    private String accessSecret;

    // Optional; e.g. "auto" for Cloudflare R2. Empty keeps the SDK's region lookup.
    @Value("${minio.region:}")
    private String region;

    @Bean
    public MinioClient minioClient() {
        return buildClient(url, accessKey, accessSecret, region);
    }

    static MinioClient buildClient(String url, String accessKey, String accessSecret, String region) {
        MinioClient.Builder builder = MinioClient.builder()
                .endpoint(url)
                .credentials(accessKey, accessSecret);

        if (region != null && !region.isBlank()) {
            builder.region(region);
        }

        return builder.build();
    }
}
