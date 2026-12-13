package com.example.ranker.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pattern: Strategy (a {@link RelevanceScorer}). The cosine similarity between a TF-IDF vector
 * of the paper and a vector of the profile (spec section 5).
 *
 * <ul>
 *   <li>Words are the runs of {@code a-z} and {@code 0-9} in the lower-cased text.</li>
 *   <li>The corpus is the given papers plus the paper being scored (counted once if the
 *       corpus already holds it). idf(w) = ln((1 + N) / (1 + df(w))) + 1.</li>
 *   <li>Paper vector: count of w in title and abstract × idf(w). Profile vector: each word of
 *       a keyword gets the keyword's weight, summed over keywords that share the word.</li>
 *   <li>The score is 0 when either vector is all zeros.</li>
 * </ul>
 */
public class TfIdfScorer implements RelevanceScorer {

    @Override
    public double score(Paper paper, InterestProfile profile, Collection<Paper> corpus) {
        return score(paper, profileVector(profile), DocumentFrequencies.of(corpus));
    }

    /**
     * Gives the same scores as {@link #score} for each paper, but builds the profile vector and
     * the document frequencies once instead of once per paper.
     */
    @Override
    public Map<String, Double> scoreAll(Collection<Paper> papers, InterestProfile profile) {
        Map<String, Double> profileVector = profileVector(profile);
        DocumentFrequencies frequencies = DocumentFrequencies.of(papers);
        Map<String, Double> scores = new LinkedHashMap<>();
        for (Paper paper : papers) {
            scores.put(paper.paperId(), score(paper, profileVector, frequencies));
        }
        return scores;
    }

    private static double score(Paper paper, Map<String, Double> profileVector, DocumentFrequencies frequencies) {
        Map<String, Integer> counts = new HashMap<>();
        for (String word : words(textOf(paper))) {
            counts.merge(word, 1, Integer::sum);
        }
        if (profileVector.isEmpty() || counts.isEmpty()) {
            return 0.0;
        }

        // A paper the corpus does not hold is one more document, and it contains all its words.
        int extra = frequencies.paperIds().contains(paper.paperId()) ? 0 : 1;
        int n = frequencies.size() + extra;

        double dot = 0.0;
        double paperNorm = 0.0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            String word = entry.getKey();
            int df = frequencies.counts().getOrDefault(word, 0) + extra;
            double tfIdf = entry.getValue() * (Math.log((1.0 + n) / (1.0 + df)) + 1.0);
            paperNorm += tfIdf * tfIdf;
            dot += tfIdf * profileVector.getOrDefault(word, 0.0);
        }
        double profileNorm = 0.0;
        for (double weight : profileVector.values()) {
            profileNorm += weight * weight;
        }
        double cosine = dot / (Math.sqrt(paperNorm) * Math.sqrt(profileNorm));
        return Math.max(0.0, Math.min(1.0, cosine));
    }

    private static Map<String, Double> profileVector(InterestProfile profile) {
        Map<String, Double> vector = new HashMap<>();
        profile.keywords().forEach((keyword, weight) -> {
            // A word that appears twice in one keyword still gets that keyword's weight once.
            for (String word : new LinkedHashSet<>(words(keyword))) {
                vector.merge(word, weight, Double::sum);
            }
        });
        return vector;
    }

    private static String textOf(Paper paper) {
        // The space keeps the last word of the title apart from the first word of the abstract.
        return (paper.title() == null ? "" : paper.title()) + " " + (paper.summary() == null ? "" : paper.summary());
    }

    private static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        for (String word : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (!word.isEmpty()) {
                words.add(word);
            }
        }
        return words;
    }

    /**
     * What idf needs from a corpus: its size, which paper ids it holds, and for each word the
     * number of its papers that contain the word. Built in one pass over the corpus.
     */
    private record DocumentFrequencies(int size, Set<String> paperIds, Map<String, Integer> counts) {

        static DocumentFrequencies of(Collection<Paper> corpus) {
            Set<String> paperIds = new HashSet<>();
            Map<String, Integer> counts = new HashMap<>();
            for (Paper paper : corpus) {
                paperIds.add(paper.paperId());
                for (String word : new HashSet<>(words(textOf(paper)))) {
                    counts.merge(word, 1, Integer::sum);
                }
            }
            return new DocumentFrequencies(corpus.size(), paperIds, counts);
        }
    }
}
