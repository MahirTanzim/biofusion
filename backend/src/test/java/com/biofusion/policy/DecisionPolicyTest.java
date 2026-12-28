package com.biofusion.policy;

import static org.junit.jupiter.api.Assertions.*;

import com.biofusion.policy.domain.DecisionPolicy;
import com.biofusion.policy.domain.DecisionPolicy.Decision;
import org.junit.jupiter.api.Test;

class DecisionPolicyTest {
    @Test
    void classifiesScoresAtThePolicyBoundaries() {
        assertEquals(Decision.MATCH, DecisionPolicy.classify(0.70, 0.45, 0.70));
        assertEquals(Decision.INCONCLUSIVE, DecisionPolicy.classify(0.60, 0.45, 0.70));
        assertEquals(Decision.NO_MATCH, DecisionPolicy.classify(0.44, 0.45, 0.70));
    }

    @Test
    void fusionRequiresBothModalitiesToAgree() {
        assertEquals(Decision.MATCH,
                DecisionPolicy.fuse(Decision.MATCH, Decision.MATCH));
        assertEquals(Decision.NO_MATCH,
                DecisionPolicy.fuse(Decision.NO_MATCH, Decision.NO_MATCH));
        assertEquals(Decision.INCONCLUSIVE,
                DecisionPolicy.fuse(Decision.MATCH, Decision.NO_MATCH));
        assertEquals(Decision.ERROR,
                DecisionPolicy.fuse(Decision.ERROR, Decision.MATCH));
    }
}
