package com.dlp.platform.etl.stage;

import com.dlp.platform.etl.pipeline.EtlContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ParseStageTest {

    private final ParseStage stage = new ParseStage(new ObjectMapper());

    @Test
    void parsesJson() {
        EtlContext ctx = EtlContext.init("{\"host\":\"h1\",\"user\":\"u1\",\"event\":\"login_failed\"}", "HTTP", "t1", "tr");
        stage.process(ctx);
        assertThat(ctx.getParsed()).containsEntry("host", "h1");
        assertThat(ctx.getParsed()).containsEntry("event", "login_failed");
    }

    @Test
    void parsesKeyValuePairs() {
        EtlContext ctx = EtlContext.init("host=h1 user=u1 ip=10.0.0.1", "SYSLOG", "t1", "tr");
        stage.process(ctx);
        assertThat(ctx.getParsed()).containsEntry("host", "h1");
        assertThat(ctx.getParsed()).containsEntry("ip", "10.0.0.1");
    }

    @Test
    void parsesCef() {
        EtlContext ctx = EtlContext.init("CEF:0|Vendor|Product|1.0|100|Login Failed|6|src=10.0.0.1 suser=admin", "SIEM", "t1", "tr");
        stage.process(ctx);
        assertThat(ctx.getParsed()).containsEntry("cef_vendor", "Vendor");
        assertThat(ctx.getParsed()).containsEntry("cef_name", "Login Failed");
        assertThat(ctx.getParsed()).containsEntry("src", "10.0.0.1");
        assertThat(ctx.getParsed()).containsEntry("suser", "admin");
    }

    @Test
    void unstructuredFallsBackToRaw() {
        EtlContext ctx = EtlContext.init("just some text no structure", "HTTP", "t1", "tr");
        stage.process(ctx);
        assertThat(ctx.getParsed()).containsEntry("raw", "just some text no structure");
    }
}
