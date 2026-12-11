package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PaperFilterTest {

    private final Paper paper = TestPapers.withSummary("We study ...");

    /** A filter with a fixed answer that remembers whether it was asked. */
    private static final class FixedFilter extends PaperFilter {

        private final boolean answer;
        private boolean asked;

        FixedFilter(boolean answer) {
            this.answer = answer;
        }

        @Override
        protected boolean passes(Paper paper) {
            asked = true;
            return answer;
        }
    }

    @Test
    void aFilterWithoutNextDecidesAlone() {
        assertThat(new FixedFilter(true).accepts(paper)).isTrue();
        assertThat(new FixedFilter(false).accepts(paper)).isFalse();
    }

    @Test
    void theChainAcceptsWhenEveryFilterPasses() {
        FixedFilter first = new FixedFilter(true);
        FixedFilter second = new FixedFilter(true);
        first.setNext(second);

        assertThat(first.accepts(paper)).isTrue();
        assertThat(second.asked).isTrue();
    }

    @Test
    void theChainStopsAtTheFirstRejection() {
        FixedFilter first = new FixedFilter(false);
        FixedFilter second = new FixedFilter(true);
        first.setNext(second);

        assertThat(first.accepts(paper)).isFalse();
        assertThat(second.asked).isFalse();
    }

    @Test
    void aLaterFilterCanReject() {
        FixedFilter first = new FixedFilter(true);
        FixedFilter second = new FixedFilter(false);
        first.setNext(second);

        assertThat(first.accepts(paper)).isFalse();
        assertThat(first.asked).isTrue();
    }

    @Test
    void setNextReturnsTheNextFilterSoAChainIsBuiltInOneLine() {
        FixedFilter first = new FixedFilter(true);
        FixedFilter second = new FixedFilter(true);
        FixedFilter third = new FixedFilter(false);

        PaperFilter returned = first.setNext(second);
        returned.setNext(third);

        assertThat(returned).isSameAs(second);
        assertThat(first.accepts(paper)).isFalse();
        assertThat(third.asked).isTrue();
    }

    @Test
    void setNextRejectsAMissingFilter() {
        assertThatThrownBy(() -> new FixedFilter(true).setNext(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void acceptsRejectsAMissingPaper() {
        assertThatThrownBy(() -> new FixedFilter(true).accepts(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void theChainInSpecOrderDropsEmptyAndWithdrawnPapers() {
        // The order CollectorConfig will wire (spec section 5): empty abstract first, then withdrawn.
        PaperFilter chain = new EmptyAbstractFilter();
        chain.setNext(new WithdrawnFilter());

        assertThat(chain.accepts(TestPapers.withSummary("We study ..."))).isTrue();
        assertThat(chain.accepts(TestPapers.withSummary(null))).isFalse();
        assertThat(chain.accepts(TestPapers.withSummary("   "))).isFalse();
        assertThat(chain.accepts(TestPapers.withSummary("This paper has been withdrawn."))).isFalse();
    }
}
