package com.biofusion.matching.domain;

public interface BiometricMatcher {
    enum Modality { FACE, FINGERPRINT }
    record Info(String engine, String modelVersion, String templateFormat, boolean simulated) {}

    Modality modality();
    Info info();
    byte[] extract(byte[] image);
}