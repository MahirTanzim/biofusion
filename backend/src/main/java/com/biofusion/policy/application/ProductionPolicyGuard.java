package com.biofusion.policy.application;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("prod")
public class ProductionPolicyGuard implements ApplicationRunner {
    private final PolicyService policies;

    public ProductionPolicyGuard(PolicyService policies) {
        this.policies = policies;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!policies.active().calibrated()) {
            throw new IllegalStateException(
                    "Production profile refuses an uncalibrated fusion policy");
        }
    }
}
