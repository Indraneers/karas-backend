package com.twistercambodia.karasbackend.karas.controller;

import com.twistercambodia.karasbackend.karas.entity.AppConfig;
import com.twistercambodia.karasbackend.karas.repository.AppConfigRepository;
import com.twistercambodia.karasbackend.storage.service.StorageService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/config")
public class ConfigController {
    private AppConfigRepository appConfigRepository;
    private StorageService storageService;

    public ConfigController(AppConfigRepository appConfigRepository, StorageService storageService) {
        this.appConfigRepository = appConfigRepository;
        this.storageService = storageService;
    }

    @GetMapping
    public AppConfig getAppConfig() {
        List<AppConfig> appConfigs = appConfigRepository.findAll();

        if (appConfigs.isEmpty()) {
            createDefaultAppConfig();
            return withLogoUrl(appConfigRepository.findAll().get(0));
        }

        return withLogoUrl(appConfigs.get(0));
    }

    @PutMapping
    public AppConfig setAppConfig(
            @RequestPart("data") AppConfig karasAppConfig,
            @RequestPart(value = "file", required = false) MultipartFile file
    ) throws IOException {

        List<AppConfig> appConfigs = appConfigRepository.findAll();

        if (appConfigs.isEmpty()) {
            createDefaultAppConfig();
        }

        AppConfig appConfig = appConfigRepository.findAll().get(0);

        if (file != null) {
            appConfig.setLogo("/karas/logo.png");
            storageService.uploadFile(
                    "/karas/logo.png",
                    file.getInputStream()
            );
        }
        appConfig.setPhoneNumbers(karasAppConfig.getPhoneNumbers());
        appConfig.setBranchNameEn(karasAppConfig.getBranchNameEn());
        appConfig.setBranchNameKh(karasAppConfig.getBranchNameKh());
        appConfig.setAddressEn(karasAppConfig.getAddressEn());
        appConfig.setAddressKh(karasAppConfig.getAddressKh());

        return withLogoUrl(this.appConfigRepository.save(appConfig));
    }

    // A storage outage must not break loading the config (invoices, header), so a failed
    // signing just leaves logoUrl empty and the UI falls back to the default logo.
    private AppConfig withLogoUrl(AppConfig appConfig) {
        String logo = appConfig.getLogo();
        if (logo != null && !logo.isEmpty()) {
            try {
                appConfig.setLogoUrl(storageService.generatePresignedUrl(logo, Duration.ofHours(12)));
            } catch (RuntimeException e) {
                appConfig.setLogoUrl(null);
            }
        }
        return appConfig;
    }

    private void createDefaultAppConfig() {
        AppConfig defaultAppConfig = new AppConfig();
        List<String> phoneNumbers = new ArrayList<>();
        phoneNumbers.add("010 898 009");
        defaultAppConfig.setPhoneNumbers(phoneNumbers);
        this.appConfigRepository.save(defaultAppConfig);
    }
}
