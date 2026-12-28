package com.biofusion.matching.infrastructure;

import com.biofusion.matching.domain.BiometricMatcher;
import com.biofusion.shared.ApiException;
import com.machinezoo.sourceafis.FingerprintImage;
import com.machinezoo.sourceafis.FingerprintImageOptions;
import com.machinezoo.sourceafis.FingerprintMatcher;
import com.machinezoo.sourceafis.FingerprintTemplate;
import java.util.concurrent.*;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "biofusion.simulated-matcher", havingValue = "false", matchIfMissing = true)
public class SourceAfisMatcher implements BiometricMatcher {
    private static final Info INFO =
            new Info("sourceafis", "3.18.1", "sourceafis-cbor", false);
    private final ExecutorService pool = Executors.newFixedThreadPool(4);

    @Override public Modality modality() { return Modality.FINGERPRINT; }
    @Override public Info info() { return INFO; }
    @Override public boolean available() { return true; }

    @Override
    public byte[] extract(byte[] image, CaptureDetails details) {
        if (details == null || details.dpi() == null || details.dpi() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MISSING_CAPTURE_DETAILS",
                    "Fingerprint dpi is required");
        }
        try {
            var options = new FingerprintImageOptions().dpi(details.dpi());
            return run(() -> new FingerprintTemplate(
                    new FingerprintImage(image, options)).toByteArray());
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_INPUT",
                    "Fingerprint image is invalid");
        }
    }

    @Override
    public double compare(byte[] probe, byte[] reference) {
        try {
            return run(() -> new FingerprintMatcher(new FingerprintTemplate(probe))
                    .match(new FingerprintTemplate(reference)));
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INCOMPATIBLE_TEMPLATE",
                    "Fingerprint template is incompatible");
        }
    }

    @PreDestroy
    void shutdown() {
        pool.shutdownNow();
    }

    private <T> T run(Callable<T> work) {
        var future = pool.submit(work);
        try {
            return future.get(5, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "TIMEOUT",
                    "Fingerprint matcher timed out");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "TIMEOUT",
                    "Fingerprint matcher timed out");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ApiException api) throw api;
            if (e.getCause() instanceof IllegalArgumentException) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "INCOMPATIBLE_TEMPLATE",
                        "Fingerprint template is incompatible");
            }
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INTERNAL",
                    "Fingerprint matcher failed");
        }
    }
}
