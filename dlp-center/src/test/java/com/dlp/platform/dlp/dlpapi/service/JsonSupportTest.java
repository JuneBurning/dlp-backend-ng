package com.dlp.platform.dlp.dlpapi.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link JsonSupport} 单元测试：真实 ObjectMapper，覆盖序列化/反序列化的正常与边界分支。
 */
class JsonSupportTest {

    private JsonSupport json;

    @BeforeEach
    void setup() {
        json = new JsonSupport(new ObjectMapper());
    }

    @Test
    void toJson_serializesObject() {
        String s = json.toJson(Map.of("a", 1, "b", "x"));
        assertThat(s).contains("\"a\":1").contains("\"b\":\"x\"");
    }

    @Test
    void toJson_nullInput_returnsNull() {
        assertThat(json.toJson(null)).isNull();
    }

    @Test
    void parse_validJson_returnsMap() {
        Object o = json.parse("{\"k\":\"v\",\"n\":3}");
        assertThat(o).isInstanceOf(Map.class);
        @SuppressWarnings("unchecked")
        Map<String, Object> m = (Map<String, Object>) o;
        assertThat(m).containsEntry("k", "v").containsEntry("n", 3);
    }

    @Test
    void parse_nullOrBlank_returnsNull() {
        assertThat(json.parse(null)).isNull();
        assertThat(json.parse("   ")).isNull();
    }

    @Test
    void parse_invalidJson_returnsRawString() {
        // 无法解析时返回原始字符串（兜底，不抛异常）
        String raw = "{not-json";
        assertThat(json.parse(raw)).isEqualTo(raw);
    }

    @Test
    void parseStringList_validArray_returnsList() {
        List<String> list = json.parseStringList("[\"a\",\"b\",\"c\"]");
        assertThat(list).containsExactly("a", "b", "c");
    }

    @Test
    void parseStringList_nullOrBlank_returnsEmpty() {
        assertThat(json.parseStringList(null)).isEmpty();
        assertThat(json.parseStringList("  ")).isEmpty();
    }

    @Test
    void parseStringList_invalidJson_returnsEmpty() {
        assertThat(json.parseStringList("not-a-list")).isEmpty();
    }

    @Test
    void parseMap_validObject_returnsMap() {
        Map<String, Object> m = json.parseMap("{\"x\":1,\"y\":\"z\"}");
        assertThat(m).containsEntry("x", 1).containsEntry("y", "z");
    }

    @Test
    void parseMap_nullOrBlank_returnsEmpty() {
        assertThat(json.parseMap(null)).isEmpty();
        assertThat(json.parseMap("")).isEmpty();
    }

    @Test
    void parseMap_invalidJson_returnsEmpty() {
        assertThat(json.parseMap("[1,2,3]")).isEmpty();
    }

    @Test
    void roundTrip_listOfString() {
        List<String> src = List.of("alpha", "beta", "中文");
        String encoded = json.toJson(src);
        assertThat(json.parseStringList(encoded)).containsExactly("alpha", "beta", "中文");
    }
}
