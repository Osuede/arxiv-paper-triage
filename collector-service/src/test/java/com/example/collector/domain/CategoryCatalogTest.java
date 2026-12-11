package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CategoryCatalogTest {

    private final CategoryCatalog catalog = new CategoryCatalog();

    @ParameterizedTest
    @ValueSource(strings = {"cs.LG", "cs.AI", "cs.CL", "cs.CV", "stat.ML"})
    void acceptsEverySupportedCategory(String category) {
        assertThatCode(() -> catalog.require(category)).doesNotThrowAnyException();
    }

    @Test
    void rejectsAnUnknownCategoryAndNamesIt() {
        CategoryNotFoundException e = assertThrows(CategoryNotFoundException.class, () -> catalog.require("xx.YY"));

        assertThat(e.category()).isEqualTo("xx.YY");
        assertThat(e).hasMessage("Category 'xx.YY' is not supported");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CS.LG", "cs.lg", "Stat.ML", " cs.LG", "cs.LG ", "cs"})
    void matchesOnlyTheExactName(String category) {
        assertThatThrownBy(() -> catalog.require(category)).isInstanceOf(CategoryNotFoundException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void rejectsAMissingCategory(String category) {
        assertThatThrownBy(() -> catalog.require(category)).isInstanceOf(CategoryNotFoundException.class);
    }
}
