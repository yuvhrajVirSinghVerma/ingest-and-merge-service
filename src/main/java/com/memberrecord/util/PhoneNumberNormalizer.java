package com.memberrecord.util;

import java.util.Optional;
import java.util.regex.Pattern;

/** Turns US numbers into one format, or says they cannot be dialled. */
public final class PhoneNumberNormalizer {

    private static final Pattern NORTH_AMERICAN = Pattern.compile("[2-9]\\d{2}[2-9]\\d{6}");

    private PhoneNumberNormalizer() {
    }

    public static Optional<String> normalise(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() == 11 && digits.startsWith("1")) {
            digits = digits.substring(1);
        }
        return NORTH_AMERICAN.matcher(digits).matches() ? Optional.of("+1" + digits) : Optional.empty();
    }

    /** True for null, blank and placeholders such as "N/A": nothing was supplied at all. */
    public static boolean isMissing(String raw) {
        return raw == null || raw.isBlank() || raw.strip().equalsIgnoreCase("n/a");
    }
}
