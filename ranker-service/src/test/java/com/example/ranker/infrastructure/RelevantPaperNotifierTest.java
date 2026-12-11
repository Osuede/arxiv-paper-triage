package com.example.ranker.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.event.EventListener;

import com.example.ranker.domain.PaperRelevantEvent;
import com.example.ranker.domain.RankedPaper;
import com.example.ranker.domain.TestPapers;

@ExtendWith(OutputCaptureExtension.class)
class RelevantPaperNotifierTest {

    @Test
    void logsTheIdScoreAndTitle(CapturedOutput output) {
        RankedPaper paper = new RankedPaper(TestPapers.paper("2612.00001", "Genomics of maize", "Abstract"), 0.75);

        new RelevantPaperNotifier().onRelevant(new PaperRelevantEvent(paper));

        assertThat(output).contains("Relevant paper 2612.00001 (score 0.75): Genomics of maize");
    }

    @Test
    void roundsTheScoreToTwoDecimals(CapturedOutput output) {
        RankedPaper paper = new RankedPaper(TestPapers.paper("2612.00002", "Title", "Abstract"), 2.0 / 3);

        new RelevantPaperNotifier().onRelevant(new PaperRelevantEvent(paper));

        assertThat(output).contains("Relevant paper 2612.00002 (score 0.67): Title");
    }

    @Test
    void listensForSpringEvents() throws NoSuchMethodException {
        Method onRelevant = RelevantPaperNotifier.class.getMethod("onRelevant", PaperRelevantEvent.class);

        assertThat(onRelevant.isAnnotationPresent(EventListener.class)).isTrue();
    }
}
