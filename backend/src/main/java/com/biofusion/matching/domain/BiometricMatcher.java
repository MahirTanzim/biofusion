package com.biofusion.matching.domain;

public interface BiometricMatcher {
    enum Modality { FACE, FINGERPRINT }
    record Info(String engine, String modelVersion, String templateFormat, boolean simulated) {}
    record CaptureDetails(Integer fingerPosition, Integer dpi) {}

    Modality modality();
    Info info();
    boolean available();
    byte[] extract(byte[] image, CaptureDetails details);
    double compare(byte[] probe, byte[] reference);
}