package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.config.CjProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * 服务健康检查接口。
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    private final CjProperties cjProperties;

    public HealthController(CjProperties cjProperties) {
        this.cjProperties = cjProperties;
    }

    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health() {
        return ApiResponse.ok(Map.of(
                "status", "UP",
                "brand", cjProperties.getBrand().getName(),
                "timestamp", Instant.now().toString()
        ));
    }
}
