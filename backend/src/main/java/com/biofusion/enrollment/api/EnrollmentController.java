package com.biofusion.enrollment.api;

import com.biofusion.enrollment.application.EnrollmentService;
import com.biofusion.enrollment.application.EnrollmentService.*;
import com.biofusion.matching.domain.BiometricMatcher.Modality;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class EnrollmentController {
    enum BasisType { CONSENT, CONTRACT, LEGAL_OBLIGATION }
    record Basis(@NotNull BasisType basisType, @NotBlank @Size(max = 200) String evidenceRef) {}
    record Create(@NotNull UUID legalBasisId) {}
    record Activate(@NotNull Integer version) {}
    record Revoke(@NotBlank @Size(max = 500) String reason, @NotNull Integer version) {}

    private final EnrollmentService service;

    public EnrollmentController(EnrollmentService service) { this.service = service; }

    @PostMapping("/persons/{personId}/legal-bases")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> basis(@PathVariable UUID personId, @Valid @RequestBody Basis r, Authentication auth) {
        return Map.of("id", service.recordBasis(personId, r.basisType().name(), r.evidenceRef(), auth.getName()));
    }

    @PostMapping("/legal-bases/{id}/withdrawal")
    void withdraw(@PathVariable UUID id) { service.withdrawBasis(id); }

    @PostMapping("/persons/{personId}/enrollments")
    @ResponseStatus(HttpStatus.CREATED)
    View create(@PathVariable UUID personId, @Valid @RequestBody Create r) {
        return service.create(personId, r.legalBasisId());
    }

    @GetMapping("/enrollments/{id}")
    View get(@PathVariable UUID id) { return service.get(id); }

    @PostMapping("/enrollments/{id}/samples")
    @ResponseStatus(HttpStatus.CREATED)
    SampleResult sample(@PathVariable UUID id, @RequestParam Modality modality,
            @RequestParam MultipartFile file,
            @RequestParam(required = false) Integer fingerPosition,
            @RequestParam(required = false) Integer dpi) throws IOException {
        return service.addSample(id, modality, file.getBytes(), fingerPosition, dpi);
    }

    @PostMapping("/enrollments/{id}/activation")
    View activate(@PathVariable UUID id, @Valid @RequestBody Activate r) {
        return service.activate(id, r.version());
    }

    @PostMapping("/enrollments/{id}/revocation")
    View revoke(@PathVariable UUID id, @Valid @RequestBody Revoke r) {
        return service.revoke(id, r.reason(), r.version());
    }

    @PostMapping("/enrollments/{id}/deletion-requests")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void deletion(@PathVariable UUID id) { service.requestDeletion(id); }
}