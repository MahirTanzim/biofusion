package com.biofusion.matching.api;

import com.biofusion.matching.domain.BiometricMatcher;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MatcherHealthController {
    record Health(String modality, String engine, String modelVersion,
                  boolean available, boolean simulated) {}

    private final List<BiometricMatcher> matchers;

    public MatcherHealthController(List<BiometricMatcher> matchers) {
        this.matchers = matchers;
    }

    @GetMapping("/api/v1/matchers/health")
    List<Health> health() {
        return matchers.stream().map(m -> {
            var info = m.info();
            return new Health(m.modality().name(), info.engine(), info.modelVersion(),
                    m.available(), info.simulated());
        }).toList();
    }
}
