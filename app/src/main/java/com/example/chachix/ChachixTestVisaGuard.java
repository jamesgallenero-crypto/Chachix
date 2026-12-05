package com.example.chachix;

import java.util.regex.Pattern;

/**
 * Accepts one well-known PRINTED TEST NUMBER for a classroom-only demonstration.
 * Real bank card numbers never pass this guard, and no card data is stored.
 */
public final class ChachixTestVisaGuard {
    private static final Pattern DEMO_NUMBER = Pattern.compile(
            "(?<![0-9])4242[\\s-]*4242[\\s-]*4242[\\s-]*4242(?![0-9])"
    );

    private ChachixTestVisaGuard() { }

    public static boolean isPrintedDemoVisa(String recognizedText) {
        return recognizedText != null && DEMO_NUMBER.matcher(recognizedText).find();
    }
}
