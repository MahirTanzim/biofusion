package com.biofusion.policy.domain;

public final class DecisionPolicy {
    public enum Decision { MATCH, NO_MATCH, INCONCLUSIVE, ERROR }

    private DecisionPolicy() {}

    public static Decision classify(double score, double reject, double accept) {
        if (score >= accept) return Decision.MATCH;
        if (score < reject) return Decision.NO_MATCH;
        return Decision.INCONCLUSIVE;
    }

    public static Decision fuse(Decision face, Decision fingerprint) {
        if (face == Decision.ERROR || fingerprint == Decision.ERROR) return Decision.ERROR;
        if (face == Decision.MATCH && fingerprint == Decision.MATCH) return Decision.MATCH;
        if (face == Decision.NO_MATCH && fingerprint == Decision.NO_MATCH) return Decision.NO_MATCH;
        return Decision.INCONCLUSIVE;
    }
}
