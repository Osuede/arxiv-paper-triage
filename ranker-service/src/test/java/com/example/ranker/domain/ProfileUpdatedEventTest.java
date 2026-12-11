package com.example.ranker.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ProfileUpdatedEventTest {

    @Test
    void carriesNoDataSoAnyTwoAreEqual() {
        assertThat(new ProfileUpdatedEvent()).isEqualTo(new ProfileUpdatedEvent());
        assertThat(ProfileUpdatedEvent.class.getRecordComponents()).isEmpty();
    }
}
