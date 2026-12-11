package com.example.ranker.domain;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Pattern: Strategy (a {@link RelevanceScorer}). Score = sum of the weights of the keywords
 * found in the title or abstract / sum of all weights (spec section 5).
 *
 * <p>Title, abstract and keywords are lower-cased and every run of whitespace, line breaks
 * included, becomes one space. A keyword then matches only as a whole word or phrase: the
 * characters around it must not be letters or digits. The corpus is not used.
 */
public class KeywordScorer implements RelevanceScorer {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final String NOT_AFTER_WORD = "(?<![\\p{L}\\p{N}])";
    private static final String NOT_BEFORE_WORD = "(?![\\p{L}\\p{N}])";

    @Override
    public double score(Paper paper, InterestProfile profile, Collection<Paper> corpus) {
        String title = normalise(paper.title());
        String summary = normalise(paper.summary());
        double total = 0.0;
        double matched = 0.0;
        for (Map.Entry<String, Double> entry : profile.keywords().entrySet()) {
            total += entry.getValue();
            Pattern keyword = Pattern.compile(NOT_AFTER_WORD + Pattern.quote(normalise(entry.getKey())) + NOT_BEFORE_WORD);
            if (keyword.matcher(title).find() || keyword.matcher(summary).find()) {
                matched += entry.getValue();
            }
        }
        return total == 0.0 ? 0.0 : Math.min(1.0, matched / total);
    }

    private static String normalise(String text) {
        return text == null ? "" : WHITESPACE.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }
}
