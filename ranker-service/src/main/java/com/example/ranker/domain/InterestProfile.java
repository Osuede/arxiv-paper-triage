package com.example.ranker.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The researcher's interests: keywords with weights (spec section 5).
 *
 * <p>Every profile is normalised and checked when it is made: keywords are trimmed and
 * lower-cased, and each keyword and weight must follow the rules. Only the number of keywords
 * differs: {@link #empty()} is the starting profile with none, while {@link #of(Map)}, used for
 * a profile the user sends, needs at least one.
 */
public record InterestProfile(Map<String, Double> keywords) {

    public static final int MAX_KEYWORDS = 20;
    public static final int MAX_KEYWORD_LENGTH = 40;
    public static final double MAX_WEIGHT = 10.0;

    private static final Pattern KEYWORD = Pattern.compile("[\\p{L}\\p{Nd} -]{1," + MAX_KEYWORD_LENGTH + "}");
    private static final Pattern LETTER_OR_DIGIT = Pattern.compile("[\\p{L}\\p{Nd}]");

    public InterestProfile {
        if (keywords == null) {
            throw new InvalidProfileException("A profile needs a keywords object");
        }
        if (keywords.size() > MAX_KEYWORDS) {
            throw new InvalidProfileException("A profile has at most " + MAX_KEYWORDS
                    + " keywords, but this one has " + keywords.size());
        }
        Map<String, Double> normalised = new LinkedHashMap<>();
        keywords.forEach((keyword, weight) -> {
            String key = normalise(keyword);
            checkWeight(key, weight);
            if (normalised.putIfAbsent(key, weight) != null) {
                throw new InvalidProfileException("Keyword '" + key + "' appears more than once");
            }
        });
        keywords = Collections.unmodifiableMap(normalised);
    }

    /** The profile the ranker starts with. Every paper scores 0 against it. */
    public static InterestProfile empty() {
        return new InterestProfile(Map.of());
    }

    /** A profile the user sets: the rules of spec section 5, including at least one keyword. */
    public static InterestProfile of(Map<String, Double> keywords) {
        InterestProfile profile = new InterestProfile(keywords);
        if (profile.keywords().isEmpty()) {
            throw new InvalidProfileException("A profile needs at least 1 keyword");
        }
        return profile;
    }

    private static String normalise(String keyword) {
        String key = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        if (!KEYWORD.matcher(key).matches() || !LETTER_OR_DIGIT.matcher(key).find()) {
            throw new InvalidProfileException("Keyword '" + key + "' must be 1 to " + MAX_KEYWORD_LENGTH
                    + " letters, digits, spaces or hyphens, with at least one letter or digit");
        }
        return key;
    }

    private static void checkWeight(String keyword, Double weight) {
        // Written so that a missing weight or NaN also fails.
        if (weight == null || !(weight > 0.0 && weight <= MAX_WEIGHT)) {
            throw new InvalidProfileException("The weight of '" + keyword
                    + "' must be greater than 0 and at most " + (int) MAX_WEIGHT + ", but was " + weight);
        }
    }
}
