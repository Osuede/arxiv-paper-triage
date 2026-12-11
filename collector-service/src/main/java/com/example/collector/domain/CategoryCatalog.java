package com.example.collector.domain;

import java.util.Set;

/** The arXiv categories the collector supports (spec section 5). Matching is exact and case-sensitive. */
public class CategoryCatalog {

    private static final Set<String> SUPPORTED = Set.of("cs.LG", "cs.AI", "cs.CL", "cs.CV", "stat.ML");

    /**
     * Does nothing for a supported category.
     *
     * @throws CategoryNotFoundException if the category is not supported
     */
    public void require(String category) {
        if (category == null || !SUPPORTED.contains(category)) {
            throw new CategoryNotFoundException(category);
        }
    }
}
