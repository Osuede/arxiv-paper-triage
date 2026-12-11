package com.example.ranker.infrastructure;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;

import com.example.ranker.domain.PaperRelevantEvent;
import com.example.ranker.domain.RankedPaper;

/**
 * Pattern: Observer. Announces a relevant paper (UC-5) by logging its id, score and title.
 * Scoring does not know this class exists, so another kind of notice (mail, chat) can be added
 * as another listener without changing it.
 */
public class RelevantPaperNotifier {

    private static final Logger log = LoggerFactory.getLogger(RelevantPaperNotifier.class);

    @EventListener
    public void onRelevant(PaperRelevantEvent e) {
        RankedPaper ranked = e.paper();
        log.info("Relevant paper {} (score {}): {}", ranked.paper().paperId(),
                String.format(Locale.ROOT, "%.2f", ranked.score()), ranked.paper().title());
    }
}
