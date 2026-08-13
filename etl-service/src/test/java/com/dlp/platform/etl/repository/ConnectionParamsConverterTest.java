package com.dlp.platform.etl.repository;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ConnectionParamsConverter} 单元测试：往返 / 特殊字符 / 空与 null。
 */
class ConnectionParamsConverterTest {

    private final ConnectionParamsConverter converter = new ConnectionParamsConverter();

    @Test
    void roundTripSimple() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("path", "/var/log/a.log");
        params.put("port", "514");
        Map<String, String> back = converter.convertToEntityAttribute(
                converter.convertToDatabaseColumn(params));
        assertThat(back).isEqualTo(params);
    }

    @Test
    void roundTripSpecialChars() {
        // 值含等号、空格、换行、中文（值被 URLEncoder 编码，不会破坏行分隔）
        Map<String, String> params = new LinkedHashMap<>();
        params.put("query", "a=b c\nd=中国");
        params.put("k=v", "x");
        Map<String, String> back = converter.convertToEntityAttribute(
                converter.convertToDatabaseColumn(params));
        assertThat(back).isEqualTo(params);
    }

    @Test
    void emptyOrNullDatabaseColumn() {
        assertThat(converter.convertToDatabaseColumn(Map.of())).isNull();
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isEmpty();
        assertThat(converter.convertToEntityAttribute("")).isEmpty();
        assertThat(converter.convertToEntityAttribute("   ")).isEmpty();
    }

    @Test
    void malformedLinesAreSkipped() {
        // 缺 = 的行跳过；空 key 跳过
        String db = "good=val\nbadline\n=novalue";
        Map<String, String> back = converter.convertToEntityAttribute(db);
        assertThat(back).containsOnlyKeys("good");
        assertThat(back.get("good")).isEqualTo("val");
    }

    @Test
    void preservesInsertionOrder() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("z", "1");
        params.put("a", "2");
        params.put("m", "3");
        Map<String, String> back = converter.convertToEntityAttribute(
                converter.convertToDatabaseColumn(params));
        assertThat(back.keySet()).containsExactly("z", "a", "m");
    }
}
