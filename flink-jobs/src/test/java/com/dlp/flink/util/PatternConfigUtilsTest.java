package com.dlp.flink.util;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PatternConfigUtilsTest {

    @Test
    void parsesListConfig() {
        Map<String, Set<String>> list = PatternConfigUtils.parseConfig2List(
                "{\"gateway\": [\"22\",\"3306\"], \"camera\": []}");
        assertThat(list.get("gateway")).containsExactlyInAnyOrder("22", "3306");
        assertThat(list.get("camera")).isEmpty();
    }

    @Test
    void parsesValueConfig() {
        Map<String, Integer> vals = PatternConfigUtils.parseConfig2Value(
                "{\"gateway\": 20, \"camera\": 5}");
        assertThat(vals.get("gateway")).isEqualTo(20);
        assertThat(vals.get("camera")).isEqualTo(5);
    }

    @Test
    void strSet2IntSetConverts() {
        Map<String, Set<String>> in = Map.of("gateway", Set.of("22", "3306"));
        Map<String, Set<Integer>> out = PatternConfigUtils.strSet2IntSet(in);
        assertThat(out.get("gateway")).containsExactlyInAnyOrder(22, 3306);
    }

    @Test
    void strSet2IntSetSkipsNonNumeric() {
        Map<String, Set<String>> in = Map.of("g", Set.of("22", "abc", "3306"));
        Map<String, Set<Integer>> out = PatternConfigUtils.strSet2IntSet(in);
        assertThat(out.get("g")).containsExactlyInAnyOrder(22, 3306);
    }
}
