package com.example.ranker.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PaperNotFoundExceptionTest {

    @Test
    void carriesThePaperIdAndSaysWhatIsWrong() {
        PaperNotFoundException e = new PaperNotFoundException("nope");

        assertThat(e.paperId()).isEqualTo("nope");
        assertThat(e).hasMessage("No paper with id 'nope' is stored");
    }

    @Test
    void isUnchecked() {
        assertThat(new PaperNotFoundException("nope")).isInstanceOf(RuntimeException.class);
    }
}
