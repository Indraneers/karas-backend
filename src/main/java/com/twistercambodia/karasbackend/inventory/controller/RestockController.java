package com.twistercambodia.karasbackend.inventory.controller;

import com.twistercambodia.karasbackend.inventory.dto.RestockRequestDto;
import com.twistercambodia.karasbackend.inventory.dto.RestockResponseDto;
import com.twistercambodia.karasbackend.inventory.entity.Restock;
import com.twistercambodia.karasbackend.inventory.service.RestockService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("restock")
public class RestockController {
    private final RestockService restockService;
    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    public RestockController(RestockService restockService) {
        this.restockService = restockService;
    }

    @GetMapping
    public Page<RestockResponseDto> getAllRestocks(
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "20") int size
    ) {
        return restockService.findAll(page, size).map(restockService::convertToRestockResponseDto);
    }

    @GetMapping("{id}")
    public RestockResponseDto getRestockById(@PathVariable("id") String id) {
        return restockService.convertToRestockResponseDto(
                restockService.findByIdOrThrowError(id)
        );
    }

    @PostMapping()
    public RestockResponseDto createRestock(
            @RequestBody RestockRequestDto restockDto,
            @AuthenticationPrincipal Jwt jwt
    ) throws Exception {
        Restock restock = restockService.create(restockDto, jwt.getSubject());
        this.logger.info("Creating restock={}", restock.getId());
        return restockService.convertToRestockResponseDto(restock);
    }
}
