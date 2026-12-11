package com.example.collector.domain;

/** The requested category is not supported. The web layer answers 404 CATEGORY_NOT_FOUND. */
public class CategoryNotFoundException extends RuntimeException {

    private final String category;

    public CategoryNotFoundException(String category) {
        super("Category '" + category + "' is not supported");
        this.category = category;
    }

    public String category() {
        return category;
    }
}
