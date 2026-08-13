package com.dlp.platform.compliance.report.service;

import com.dlp.platform.compliance.report.api.ReportApi;
import com.dlp.platform.compliance.report.repository.ReportTemplateEntity;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

/**
 * 报表渲染器（design.md §3.11 报表导出真实格式）。
 * 按 format 分派：PDF（PDFBox，含 CJK 字体嵌入）、DOCX/XLSX（Apache POI）、HTML（文本回退）。
 *
 * <p>**CJK 字体**：PDFBox standard14（Helvetica）仅 WinAnsiEncoding，CJK 抛 ".notdef"。
 * 启动时尝试从 {@code dlp.reports.pdf.cjk-font-path}（缺省 DroidSansFallbackFull.ttf）加载 CJK TTF
 * 嵌入 PDF；文件存在则 PDF 支持中文（不再 safe() 过滤），不存在则回退 standard14 + ASCII-only。
 */
@Component
public class ReportRenderer {

    private static final Logger log = LoggerFactory.getLogger(ReportRenderer.class);
    private static final float MARGIN_X = 50;
    private static final float PAGE_TOP = 750;
    private static final float LINE_HEIGHT = 18;

    private final String cjkFontPath;
    private volatile PDFont cjkFont;   // 加载成功则非 null，嵌入 PDF；失败保持 null

    public ReportRenderer(@Value("${dlp.reports.pdf.cjk-font-path:/usr/share/fonts/truetype/droid/DroidSansFallbackFull.ttf}") String cjkFontPath) {
        this.cjkFontPath = cjkFontPath;
        // 尝试加载 CJK 字体（在临时 PDDocument 中 load 后可直接复用——PDFont 需绑定 doc，故每次 render 重新 load）
    }

    /** 渲染报表为字节，按 format 分派。 */
    public byte[] render(ReportTemplateEntity tpl, ReportApi.GenerateReportRequest req) {
        List<String> lines = buildLines(tpl, req);
        String format = req.format() == null ? "" : req.format().toUpperCase();
        return switch (format) {
            case "PDF" -> renderPdf(tpl.getName(), lines);
            case "DOCX" -> renderDocx(tpl.getName(), lines);
            case "XLSX" -> renderXlsx(tpl.getName(), lines);
            default -> renderText(lines);   // HTML/CSV/其它：文本回退
        };
    }

    private List<String> buildLines(ReportTemplateEntity tpl, ReportApi.GenerateReportRequest req) {
        return List.of(
                "Compliance Report",
                "Template: " + tpl.getName() + " (" + tpl.getId() + ")",
                "Category: " + tpl.getCategory(),
                "Description: " + (tpl.getDescription() == null ? "" : tpl.getDescription()),
                "Format: " + req.format(),
                "Departments: " + (req.departments() == null || req.departments().isEmpty()
                        ? "-" : String.join(", ", req.departments())),
                "Generated: " + Instant.now()
        );
    }

    private byte[] renderPdf(String title, List<String> lines) {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            PDFont cjk = loadCjkFont(doc);
            PDFont latinFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDFont latinBold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDFont cjkFont = cjk != null ? cjk : latinFont;
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float y = PAGE_TOP;
                y -= renderMixedLine(cs, title, latinBold, cjkFont, 16, MARGIN_X, y);
                y -= LINE_HEIGHT; // 标题后空行
                for (String line : lines) {
                    y -= renderMixedLine(cs, line, latinFont, cjkFont, 11, MARGIN_X, y);
                }
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            doc.save(baos);
            log.debug("报表 PDF 渲染完成 title={} bytes={} cjk={}", title, baos.size(), cjk != null);
            return baos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("PDF 渲染失败：" + e.getMessage(), e);
        }
    }

    /**
     * 渲染一行混合 Latin+CJK 文本：按 ASCII/非 ASCII 分段，Latin 用 latinFont、CJK 用 cjkFont，
     * 逐段 beginText+setFont+showText，X 逐段推进。无 CJK 字体时非 ASCII 段被跳过（同 ASCII-only 回退）。
     * 返回本行占用高度（行距）。
     */
    private float renderMixedLine(PDPageContentStream cs, String text, PDFont latinFont, PDFont cjkFont,
                                  float fontSize, float startX, float y) throws IOException {
        if (text == null || text.isEmpty()) {
            return LINE_HEIGHT;
        }
        float x = startX;
        StringBuilder run = new StringBuilder();
        boolean curAscii = isAscii(text.charAt(0));
        for (int i = 0; i <= text.length(); i++) {
            boolean flush = i == text.length();
            if (!flush) {
                boolean a = isAscii(text.charAt(i));
                if (a != curAscii) {
                    flush = true;
                } else {
                    run.append(text.charAt(i));
                }
            }
            if (flush && run.length() > 0) {
                String seg = run.toString();
                PDFont font = curAscii ? latinFont : cjkFont;
                try {
                    cs.beginText();
                    cs.setFont(font, fontSize);
                    cs.newLineAtOffset(x, y);
                    cs.showText(seg);
                    cs.endText();
                    x += font.getStringWidth(seg) / 1000f * fontSize;
                } catch (Exception e) {
                    // 字体无该字形（如 CJK 字体无 Latin）→ 跳过该段，避免整行失败
                    cs.endText();
                }
                run.setLength(0);
                if (i < text.length()) {
                    run.append(text.charAt(i));
                    curAscii = isAscii(text.charAt(i));
                }
            }
        }
        return LINE_HEIGHT;
    }

    private static boolean isAscii(char c) {
        return c >= 0x20 && c <= 0x7e;
    }

    /** 加载 CJK 字体（每次 render 重新 load，因 PDFont 绑定 PDDocument）。失败返回 null。 */
    private PDFont loadCjkFont(PDDocument doc) {
        if (cjkFontPath == null || cjkFontPath.isBlank()) {
            return null;
        }
        File f = new File(cjkFontPath);
        if (!f.exists()) {
            return null;
        }
        try {
            return PDType0Font.load(doc, f);
        } catch (Exception e) {
            log.warn("CJK 字体加载失败 path={}: {}", cjkFontPath, e.getMessage());
            return null;
        }
    }

    private byte[] renderDocx(String title, List<String> lines) {
        try (XWPFDocument doc = new XWPFDocument()) {
            XWPFParagraph p = doc.createParagraph();
            XWPFRun titleRun = p.createRun();
            titleRun.setText(title);
            titleRun.setBold(true);
            titleRun.setFontSize(16);
            for (String line : lines) {
                XWPFParagraph para = doc.createParagraph();
                XWPFRun run = para.createRun();
                run.setText(line);
                run.setFontSize(11);
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            doc.write(baos);
            return baos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("DOCX 渲染失败：" + e.getMessage(), e);
        }
    }

    private byte[] renderXlsx(String title, List<String> lines) {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XSSFSheet sheet = wb.createSheet("Report");
            XSSFRow titleRow = sheet.createRow(0);
            XSSFCell titleCell = titleRow.createCell(0);
            titleCell.setCellValue(title);
            int rowIdx = 1;
            for (String line : lines) {
                XSSFRow row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(line);
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            return baos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("XLSX 渲染失败：" + e.getMessage(), e);
        }
    }

    private byte[] renderText(List<String> lines) {
        return String.join("\n", lines).getBytes(StandardCharsets.UTF_8);
    }
}
