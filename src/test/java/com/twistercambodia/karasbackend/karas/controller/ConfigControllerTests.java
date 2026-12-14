package com.twistercambodia.karasbackend.karas.controller;

import com.twistercambodia.karasbackend.karas.entity.AppConfig;
import com.twistercambodia.karasbackend.karas.repository.AppConfigRepository;
import com.twistercambodia.karasbackend.storage.service.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class ConfigControllerTests {
    private AppConfigRepository repository;
    private StorageService storageService;
    private ConfigController controller;

    @BeforeEach
    void setup() {
        repository = mock(AppConfigRepository.class);
        storageService = mock(StorageService.class);
        controller = new ConfigController(repository, storageService);
    }

    private AppConfig configWithLogo(String logo) {
        AppConfig config = new AppConfig();
        config.setLogo(logo);
        return config;
    }

    @Test
    void getAppConfig_signsLogoUrl() {
        when(repository.findAll()).thenReturn(List.of(configWithLogo("/karas/logo.png")));
        when(storageService.generatePresignedUrl(eq("/karas/logo.png"), any(Duration.class)))
                .thenReturn("https://signed/logo");

        AppConfig result = controller.getAppConfig();

        assertEquals("https://signed/logo", result.getLogoUrl());
        assertEquals("/karas/logo.png", result.getLogo());
    }

    @Test
    void getAppConfig_withoutLogo_doesNotCallStorage() {
        when(repository.findAll()).thenReturn(List.of(configWithLogo("")));

        AppConfig result = controller.getAppConfig();

        assertNull(result.getLogoUrl());
        verifyNoInteractions(storageService);
    }

    @Test
    void getAppConfig_storageDown_stillReturnsConfig() {
        when(repository.findAll()).thenReturn(List.of(configWithLogo("/karas/logo.png")));
        when(storageService.generatePresignedUrl(any(), any())).thenThrow(new RuntimeException("down"));

        AppConfig result = controller.getAppConfig();

        assertNull(result.getLogoUrl());
        assertEquals("/karas/logo.png", result.getLogo());
    }
}
