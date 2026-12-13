package com.fms.hr_crm.tenant.voice.provider.mock;

import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallStatus;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

/**
 * Sandbox outcomes. Picked from the {@code mock_scenario} variable, or else from the last digit of the
 * number dialled, so testers can choose an outcome without any configuration:
 * 1/0 HOT, 2 WARM, 3 COLD, 4 NOT_INTERESTED, 5 CALLBACK_REQUESTED, 6 NO_ANSWER, 7 BUSY, 8 INVALID_NUMBER, 9 FAILED.
 */
public enum MockScenario {
    HOT(NormalizedCallStatus.COMPLETED, 185),
    WARM(NormalizedCallStatus.COMPLETED, 140),
    COLD(NormalizedCallStatus.COMPLETED, 75),
    NOT_INTERESTED(NormalizedCallStatus.COMPLETED, 32),
    CALLBACK_REQUESTED(NormalizedCallStatus.COMPLETED, 48),
    NO_ANSWER(NormalizedCallStatus.NO_ANSWER, 0),
    BUSY(NormalizedCallStatus.BUSY, 0),
    INVALID_NUMBER(NormalizedCallStatus.INVALID_NUMBER, 0),
    FAILED(NormalizedCallStatus.FAILED, 0);

    public static final String VARIABLE = "mock_scenario";

    private static final MockScenario[] BY_LAST_DIGIT = {
            HOT, HOT, WARM, COLD, NOT_INTERESTED, CALLBACK_REQUESTED, NO_ANSWER, BUSY, INVALID_NUMBER, FAILED
    };

    private final NormalizedCallStatus finalStatus;
    private final int talkSeconds;

    MockScenario(NormalizedCallStatus finalStatus, int talkSeconds) {
        this.finalStatus = finalStatus;
        this.talkSeconds = talkSeconds;
    }

    public NormalizedCallStatus finalStatus() { return finalStatus; }
    public int talkSeconds() { return talkSeconds; }
    public boolean answered() { return finalStatus == NormalizedCallStatus.COMPLETED; }

    public static MockScenario resolve(String toNumber, Map<String, String> variables) {
        return Optional.ofNullable(variables.get(VARIABLE))
                .flatMap(MockScenario::byName)
                .orElseGet(() -> byLastDigit(toNumber));
    }

    private static Optional<MockScenario> byName(String name) {
        return Arrays.stream(values()).filter(s -> s.name().equalsIgnoreCase(name)).findFirst();
    }

    private static MockScenario byLastDigit(String number) {
        char last = number.charAt(number.length() - 1);
        return Character.isDigit(last) ? BY_LAST_DIGIT[last - '0'] : HOT;
    }
}
