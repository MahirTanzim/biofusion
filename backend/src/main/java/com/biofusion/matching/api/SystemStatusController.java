package com.biofusion.matching.api;

import com.biofusion.matching.infrastructure.FaceMatcherClient;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SystemStatusController {
    private final FaceMatcherClient face;

    public SystemStatusController(FaceMatcherClient face) {
        this.face = face;
    }

    @GetMapping("/api/v1/system/status")
    Map<String, Boolean> status() {
        return Map.of("backend", true, "faceMatcher", face.isAvailable());
    }
}