package com.biofusion.matching.infrastructure;

import com.biofusion.matching.domain.BiometricMatcher;
import com.biofusion.matching.domain.BiometricMatcher.CaptureDetails;
import com.biofusion.shared.ApiException;
import java.io.*;
import java.security.*;
import javax.imageio.ImageIO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpStatus;

@Configuration
@Profile("!prod")
@ConditionalOnProperty(name = "biofusion.simulated-matcher", havingValue = "true")
class SimulatedMatchers {

    @Bean BiometricMatcher simulatedFace() { return create(BiometricMatcher.Modality.FACE); }
    @Bean BiometricMatcher simulatedFinger() { return create(BiometricMatcher.Modality.FINGERPRINT); }

    private BiometricMatcher create(BiometricMatcher.Modality modality) {
        return new BiometricMatcher() {
            public Modality modality() { return modality; }
            public Info info() { return new Info("simulated-" + modality, "1", "sha256", true); }
            public boolean available() { return true; }
            public byte[] extract(byte[] image, CaptureDetails details) {
                try {
                    var img = ImageIO.read(new ByteArrayInputStream(image));
                    if (img.getWidth() < 100 || img.getHeight() < 100) {
                        throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "LOW_QUALITY", "Image too small");
                    }
                    return MessageDigest.getInstance("SHA-256").digest(image);
                } catch (IOException | NoSuchAlgorithmException e) {
                    throw new IllegalStateException(e);
                }
            }
            public double compare(byte[] probe, byte[] reference) {
                return java.util.Arrays.equals(probe, reference) ? 1.0 : 0.0;
            }
        };
    }
}