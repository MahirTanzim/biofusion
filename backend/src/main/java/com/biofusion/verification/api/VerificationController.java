package com.biofusion.verification.api;

import com.biofusion.verification.application.VerificationService;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/verifications")
public class VerificationController {
    private final VerificationService service;

    public VerificationController(VerificationService service) { this.service = service; }

    @GetMapping
    VerificationService.PageView history(@RequestParam(required = false) UUID personId,
                                         @RequestParam(required = false) Instant from,
                                         @RequestParam(required = false) Instant to,
                                         @RequestParam(required = false) String outcome,
                                         @RequestParam(required = false) String mode,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         Authentication auth) {
        boolean readAll = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("HISTORY_READ_ALL"));
        return service.history(personId, from, to, outcome, mode, page, size,
                auth.getName(), readAll);
    }

    @GetMapping("/{id}")
    VerificationService.View get(@PathVariable UUID id, Authentication auth) {
        boolean readAll = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("HISTORY_READ_ALL"));
        return service.getFor(id, auth.getName(), readAll);
    }

    @PostMapping("/face")
    @ResponseStatus(HttpStatus.CREATED)
    VerificationService.View face(@RequestParam UUID personId,
                                 @RequestParam MultipartFile faceImage,
                                 @RequestHeader("Idempotency-Key") UUID idemKey,
                                 Authentication auth) throws IOException {
        return service.verify(personId, VerificationService.Mode.FACE, faceImage.getBytes(),
                null, null, null, idemKey, auth.getName());
    }

    @PostMapping("/fingerprint")
    @ResponseStatus(HttpStatus.CREATED)
    VerificationService.View fingerprint(@RequestParam UUID personId,
                                        @RequestParam MultipartFile fingerImage,
                                        @RequestParam Integer fingerPosition,
                                        @RequestParam Integer dpi,
                                        @RequestHeader("Idempotency-Key") UUID idemKey,
                                        Authentication auth) throws IOException {
        return service.verify(personId, VerificationService.Mode.FINGERPRINT, null,
                fingerImage.getBytes(), fingerPosition, dpi, idemKey, auth.getName());
    }

    @PostMapping("/multimodal")
    @ResponseStatus(HttpStatus.CREATED)
    VerificationService.View multimodal(@RequestParam UUID personId,
                                        @RequestParam MultipartFile faceImage,
                                        @RequestParam MultipartFile fingerImage,
                                        @RequestParam Integer fingerPosition,
                                        @RequestParam Integer dpi,
                                        @RequestHeader("Idempotency-Key") UUID idemKey,
                                        Authentication auth) throws IOException {
        return service.verify(personId, VerificationService.Mode.MULTIMODAL,
                faceImage.getBytes(), fingerImage.getBytes(), fingerPosition, dpi,
                idemKey, auth.getName());
    }
}
