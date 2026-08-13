package com.dlp.flink.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BloomFilterHelperTest {

    @Test
    void missingResourceIsNotPresentAndNeverMatches() {
        BloomFilterHelper helper = BloomFilterHelper.getInstance("does-not-exist.bf");
        assertThat(helper.isPresent()).isFalse();
        assertThat(helper.mightContain("1.2.3.4")).isFalse();
    }
}
