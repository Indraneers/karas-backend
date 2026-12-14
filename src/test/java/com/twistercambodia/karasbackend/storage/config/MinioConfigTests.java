package com.twistercambodia.karasbackend.storage.config;

import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.http.Method;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MinioConfigTests {
    // nothing listens here, so any request the client makes fails fast
    private static final String UNREACHABLE_ENDPOINT = "http://127.0.0.1:1";

    private static String presign(MinioClient client) throws Exception {
        return client.getPresignedObjectUrl(
                GetPresignedObjectUrlArgs.builder()
                        .method(Method.GET)
                        .bucket("karas-bucket")
                        .object("units/abc.png")
                        .build()
        );
    }

    @Test
    void buildClient_withRegion_signsForThatRegionWithoutLookup() throws Exception {
        MinioClient client = MinioConfig.buildClient(UNREACHABLE_ENDPOINT, "key", "secret", "auto");

        String url = presign(client);

        assertTrue(url.contains("%2Fauto%2Fs3%2Faws4_request"), url);
    }

    @Test
    void buildClient_withEmptyRegion_keepsRegionLookup() {
        MinioClient client = MinioConfig.buildClient(UNREACHABLE_ENDPOINT, "key", "secret", "");

        // without a configured region the SDK asks the server for the bucket location
        assertThrows(Exception.class, () -> presign(client));
    }

    @Test
    void buildClient_withNullRegion_keepsRegionLookup() {
        MinioClient client = MinioConfig.buildClient(UNREACHABLE_ENDPOINT, "key", "secret", null);

        assertThrows(Exception.class, () -> presign(client));
    }
}
