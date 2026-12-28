package com.biofusion.matching.infrastructure;

import com.biofusion.matching.domain.BiometricMatcher;
import com.biofusion.shared.ApiException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
@ConditionalOnProperty(name = "biofusion.simulated-matcher", havingValue = "false", matchIfMissing = true)
public class FaceMatcherClient implements BiometricMatcher {
    private static final Info INFO =
            new Info("yunet-sface", "unloaded", "float32-cosine", false);

    private final RestClient client;
    private final String secret;
    private volatile Info info = INFO;

    public FaceMatcherClient(@Value("${biofusion.face-url}") String url,
                             @Value("${biofusion.face-secret}") String secret) {
        var http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
        this.secret = secret;
    }

    @Override public Modality modality() { return Modality.FACE; }
    @Override
    public Info info() {
        try {
            var response = client.get().uri("/describe")
                    .header("X-Service-Secret", secret)
                    .retrieve().body(DescribeResponse.class);
            if (response != null) {
                info = new Info(INFO.engine(), response.modelVersion(),
                        INFO.templateFormat(), false);
            }
        } catch (RestClientException ignored) {
            // Keep the last known version when the matcher is temporarily unavailable.
        }
        return info;
    }

    @Override
    public boolean available() {
        try {
            client.get().uri("/health").retrieve().toBodilessEntity();
            return true;
        } catch (RestClientException e) {
            return false;
        }
    }

    @Override
    public byte[] extract(byte[] image, CaptureDetails details) {
        try {
            var response = client.post().uri("/extract")
                    .header("X-Service-Secret", secret)
                    .contentType(org.springframework.http.MediaType.APPLICATION_OCTET_STREAM)
                    .body(image).retrieve().body(ExtractResponse.class);
            if (response == null) throw unavailable();
            return Base64.getDecoder().decode(response.template());
        } catch (RestClientResponseException e) {
            throw matcherError(e);
        } catch (RestClientException e) {
            throw unavailable();
        }
    }

    @Override
    public double compare(byte[] probe, byte[] reference) {
        try {
            var response = client.post().uri("/compare")
                    .header("X-Service-Secret", secret)
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                    .body(new CompareRequest(
                            Base64.getEncoder().encodeToString(probe),
                            Base64.getEncoder().encodeToString(reference)))
                    .retrieve().body(CompareResponse.class);
            if (response == null) throw unavailable();
            return response.score();
        } catch (RestClientResponseException e) {
            throw matcherError(e);
        } catch (RestClientException e) {
            throw unavailable();
        }
    }

    private ApiException matcherError(RestClientResponseException e) {
        String body = e.getResponseBodyAsString();
        String code = body.contains("\"code\":\"NO_SUBJECT\"") ? "NO_SUBJECT"
                : body.contains("\"code\":\"MULTIPLE_SUBJECTS\"") ? "MULTIPLE_SUBJECTS"
                : body.contains("\"code\":\"LOW_QUALITY\"") ? "LOW_QUALITY"
                : body.contains("\"code\":\"UNSUPPORTED_INPUT\"") ? "UNSUPPORTED_INPUT"
                : body.contains("\"code\":\"INCOMPATIBLE_TEMPLATE\"") ? "INCOMPATIBLE_TEMPLATE"
                : "UNAVAILABLE";
        if ("UNAVAILABLE".equals(code)) return unavailable();
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, "Face sample rejected");
    }

    private ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "UNAVAILABLE",
                "Face matcher unavailable");
    }

    private record ExtractResponse(String template) {}
    private record CompareRequest(String probe, String reference) {}
    private record CompareResponse(double score) {}
    private record DescribeResponse(String modelVersion) {}
}