package com.biofusion.matching.api;

import com.biofusion.matching.domain.BiometricMatcher;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SystemStatusController {
    private final List<BiometricMatcher> matchers;

    public SystemStatusController(List<BiometricMatcher> matchers) {
        this.matchers = matchers;
    }

    @GetMapping("/api/v1/system/status")
    Map<String, Boolean> status() {
        boolean face = matchers.stream()
                .filter(m -> m.modality() == BiometricMatcher.Modality.FACE)
                .findFirst().map(BiometricMatcher::available).orElse(false);
        return Map.of("backend", true, "faceMatcher", face);
    }
}