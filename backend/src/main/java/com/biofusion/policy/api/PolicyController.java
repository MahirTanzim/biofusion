package com.biofusion.policy.api;

import com.biofusion.policy.application.PolicyService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/policies")
public class PolicyController {
    record Create(double faceReject, double faceAccept,
                  double fingerprintReject, double fingerprintAccept, boolean calibrated) {}
    record Activate(@NotBlank @Size(max = 1000) String validationNote) {}

    private final PolicyService service;

    public PolicyController(PolicyService service) { this.service = service; }

    @GetMapping
    List<PolicyService.View> list() { return service.list(); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> create(@Valid @RequestBody Create r) {
        return Map.of("id", service.create(r.faceReject(), r.faceAccept(),
                r.fingerprintReject(), r.fingerprintAccept(), r.calibrated()));
    }

    @PostMapping("/{id}/activation")
    void activate(@PathVariable UUID id, @Valid @RequestBody Activate r, Authentication auth) {
        service.activate(id, r.validationNote(), auth.getName());
    }
}
