package com.example.ranker.domain;

/** No paper with the requested id is stored. The web layer answers 404 PAPER_NOT_FOUND. */
public class PaperNotFoundException extends RuntimeException {

    private final String paperId;

    public PaperNotFoundException(String paperId) {
        super("No paper with id '" + paperId + "' is stored");
        this.paperId = paperId;
    }

    public String paperId() {
        return paperId;
    }
}
