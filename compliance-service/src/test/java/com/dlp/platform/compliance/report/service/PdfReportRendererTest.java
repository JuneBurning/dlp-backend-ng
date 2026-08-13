package com.dlp.platform.compliance.report.service;

import com.dlp.platform.compliance.report.api.ReportApi;
import com.dlp.platform.compliance.report.repository.ReportTemplateEntity;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ReportRenderer} 单测：PDF（含 CJK 字体路径）/DOCX/XLSX/HTML 渲染。
 * OOXML（DOCX/XLSX）是 ZIP——断言 PK 魔数；PDF 断言 %PDF- 魔数。
 */
class ReportRendererTest {

    private static final String CJK_FONT = "/usr/share/fonts/truetype/droid/DroidSansFallbackFull.ttf";

    private ReportTemplateEntity template() {
        ReportTemplateEntity e = new ReportTemplateEntity();
        e.setId("tpl-1");
        e.setName("GDPR 审计报告");
        e.setCategory("compliance");
        e.setDescription("按 GDPR 条款审计");
        return e;
    }

    @Test
    void renderPdf_producesValidPdfMagic() {
        ReportRenderer renderer = new ReportRenderer(null); // 无 CJK 字体 → standard14 + ASCII
        byte[] pdf = renderer.render(template(),
                new ReportApi.GenerateReportRequest("tpl-1", "PDF", null, List.of("Fin", "HR")));
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(pdf.length).isGreaterThan(100);
    }

    @Test
    void renderPdf_withCjkFontIfAvailable() {
        // 系统有 CJK 字体则嵌入渲染中文（不抛 .notdef）；无则该测试仅验证不抛 + %PDF-
        ReportRenderer renderer = new ReportRenderer(CJK_FONT);
        byte[] pdf = renderer.render(template(),
                new ReportApi.GenerateReportRequest("tpl-1", "PDF", null, null));
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    void renderDocx_producesZipMagic() {
        ReportRenderer renderer = new ReportRenderer(null);
        byte[] docx = renderer.render(template(),
                new ReportApi.GenerateReportRequest("tpl-1", "DOCX", null, null));
        // OOXML 是 ZIP，以 PK\x03\x04 开头
        assertThat(docx[0]).isEqualTo((byte) 'P');
        assertThat(docx[1]).isEqualTo((byte) 'K');
    }

    @Test
    void renderXlsx_producesZipMagic() {
        ReportRenderer renderer = new ReportRenderer(null);
        byte[] xlsx = renderer.render(template(),
                new ReportApi.GenerateReportRequest("tpl-1", "XLSX", null, null));
        assertThat(xlsx[0]).isEqualTo((byte) 'P');
        assertThat(xlsx[1]).isEqualTo((byte) 'K');
    }

    @Test
    void renderHtml_fallsBackToText() {
        ReportRenderer renderer = new ReportRenderer(null);
        byte[] text = renderer.render(template(),
                new ReportApi.GenerateReportRequest("tpl-1", "HTML", null, null));
        String s = new String(text, StandardCharsets.UTF_8);
        assertThat(s).contains("Compliance Report").contains("Format: HTML").contains("GDPR");
    }
}
