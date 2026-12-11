package com.example.collector.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.example.collector.domain.CategoryCatalog;
import com.example.collector.domain.CategoryNotFoundException;
import com.example.collector.domain.EmptyAbstractFilter;
import com.example.collector.domain.FakePaperSource;
import com.example.collector.domain.InvalidMaxException;
import com.example.collector.domain.Paper;
import com.example.collector.domain.PaperFilter;
import com.example.collector.domain.PublishFailedException;
import com.example.collector.domain.RateLimitedException;
import com.example.collector.domain.TestPapers;
import com.example.collector.domain.UpstreamUnavailableException;
import com.example.collector.domain.WithdrawnFilter;

class CollectServiceTest {

    private final FakePaperSource source = new FakePaperSource();
    private final RecordingPaperPublisher publisher = new RecordingPaperPublisher();
    private final CollectService service = new CollectService(new CategoryCatalog(), source, filterChain(), publisher);

    /** The chain in spec order, as CollectorConfig wires it. */
    private static PaperFilter filterChain() {
        PaperFilter chain = new EmptyAbstractFilter();
        chain.setNext(new WithdrawnFilter());
        return chain;
    }

    @Test
    void publishesOneEventPerPaperAndReportsTheCount() {
        source.returning(TestPapers.withId("2612.00001"), TestPapers.withId("2612.00002"),
                TestPapers.withId("2612.00003"));

        CollectAccepted result = service.collect("cs.LG", 20);

        assertThat(result.category()).isEqualTo("cs.LG");
        assertThat(result.published()).isEqualTo(3);
        assertThat(publisher.published()).extracting(PaperFetched::paperId)
                .containsExactly("2612.00001", "2612.00002", "2612.00003");
    }

    @Test
    void dropsPapersWithNoAbstractOrThatAreWithdrawn() {
        Paper valid = TestPapers.withId("2612.00001");
        Paper noAbstract = new Paper("2612.00002", "T", " ", valid.authors(), "cs.LG", valid.publishedAt(), "l");
        Paper withdrawn = new Paper("2612.00003", "T", "This paper has been withdrawn.", valid.authors(), "cs.LG",
                valid.publishedAt(), "l");
        source.returning(valid, noAbstract, withdrawn);

        CollectAccepted result = service.collect("cs.LG", 20);

        assertThat(result.published()).isEqualTo(1);
        assertThat(publisher.published()).extracting(PaperFetched::paperId).containsExactly("2612.00001");
    }

    @Test
    void publishesNothingWhenNoPaperIsAccepted() {
        source.returning(TestPapers.withSummary(null));

        CollectAccepted result = service.collect("cs.LG", 20);

        assertThat(result.published()).isZero();
        assertThat(publisher.published()).isEmpty();
    }

    @Test
    void eachEventCopiesItsPaperAndGetsItsOwnEventId() {
        Paper first = TestPapers.withId("2612.00001");
        Paper second = TestPapers.withId("2612.00002");
        source.returning(first, second);

        service.collect("cs.LG", 20);

        PaperFetched event = publisher.published().get(0);
        assertThat(event.paperId()).isEqualTo(first.paperId());
        assertThat(event.title()).isEqualTo(first.title());
        assertThat(event.summary()).isEqualTo(first.summary());
        assertThat(event.authors()).isEqualTo(first.authors());
        assertThat(event.category()).isEqualTo(first.category());
        assertThat(event.publishedAt()).isEqualTo(first.publishedAt());
        assertThat(event.link()).isEqualTo(first.link());

        String otherEventId = publisher.published().get(1).eventId();
        assertThat(UUID.fromString(event.eventId())).isNotEqualTo(UUID.fromString(otherEventId));
    }

    @Test
    void everyFetchGetsItsOwnRandomFetchId() {
        String first = service.collect("cs.LG", 20).fetchId();
        String second = service.collect("cs.LG", 20).fetchId();

        assertThat(UUID.fromString(first)).isNotEqualTo(UUID.fromString(second));
    }

    @Test
    void asksTheSourceForTheCategoryAndMax() {
        service.collect("stat.ML", 7);

        assertThat(source.requestedCategories()).containsExactly("stat.ML");
        assertThat(source.requestedMaxes()).containsExactly(7);
    }

    @Test
    void rejectsAnUnknownCategoryWithoutCallingTheSource() {
        assertThatThrownBy(() -> service.collect("xx.YY", 20)).isInstanceOf(CategoryNotFoundException.class);

        assertThat(source.callCount()).isZero();
        assertThat(publisher.published()).isEmpty();
    }

    @Test
    void checksTheCategoryBeforeMax() {
        assertThatThrownBy(() -> service.collect("xx.YY", 0)).isInstanceOf(CategoryNotFoundException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 51, -1, Integer.MAX_VALUE})
    void rejectsMaxOutsideOneToFiftyWithoutCallingTheSource(int max) {
        InvalidMaxException e = assertThrows(InvalidMaxException.class, () -> service.collect("cs.LG", max));

        assertThat(e).hasMessage("max must be from 1 to 50, but was " + max);
        assertThat(source.callCount()).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 50})
    void acceptsMaxAtBothEnds(int max) {
        service.collect("cs.LG", max);

        assertThat(source.requestedMaxes()).containsExactly(max);
    }

    @Test
    void passesOnASourceFailureAndPublishesNothing() {
        UpstreamUnavailableException failure = new UpstreamUnavailableException("arXiv did not answer");
        source.failingWith(failure);

        assertThatThrownBy(() -> service.collect("cs.LG", 20)).isSameAs(failure);
        assertThat(publisher.published()).isEmpty();
    }

    @Test
    void passesOnARateLimit() {
        RateLimitedException failure = new RateLimitedException(Duration.ofSeconds(2));
        source.failingWith(failure);

        assertThatThrownBy(() -> service.collect("cs.LG", 20)).isSameAs(failure);
    }

    @Test
    void passesOnAPublishFailureAndEarlierEventsStayPublished() {
        PublishFailedException failure = new PublishFailedException("Kafka did not acknowledge in time");
        publisher.failingFrom(2, failure);
        source.returning(TestPapers.withId("2612.00001"), TestPapers.withId("2612.00002"),
                TestPapers.withId("2612.00003"));

        assertThatThrownBy(() -> service.collect("cs.LG", 20)).isSameAs(failure);
        assertThat(publisher.published()).extracting(PaperFetched::paperId).containsExactly("2612.00001");
    }

    @Test
    void rejectsMissingCollaborators() {
        assertThatThrownBy(() -> new CollectService(null, source, filterChain(), publisher))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new CollectService(new CategoryCatalog(), null, filterChain(), publisher))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new CollectService(new CategoryCatalog(), source, null, publisher))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new CollectService(new CategoryCatalog(), source, filterChain(), null))
                .isInstanceOf(NullPointerException.class);
    }
}
