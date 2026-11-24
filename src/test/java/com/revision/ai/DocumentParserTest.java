package com.revision.ai;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.hslf.usermodel.HSLFSlide;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextBox;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Rectangle;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentParserTest {

    private final DocumentParser parser = new DocumentParser();

    @TempDir
    Path dir;

    private void writePdf(Path file) throws Exception {
        try (PDDocument doc = new PDDocument()) {
            PDPage page1 = new PDPage();
            doc.addPage(page1);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page1)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("Page one truncation error");
                cs.endText();
            }
            doc.addPage(new PDPage());
            PDPage page3 = new PDPage();
            doc.addPage(page3);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page3)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("Short page");
                cs.endText();
            }
            doc.save(file.toFile());
        }
    }

    private void writePptx(Path file) throws Exception {
        try (XMLSlideShow ppt = new XMLSlideShow()) {
            XSLFSlide slide1 = ppt.createSlide();
            XSLFTextBox box1 = slide1.createTextBox();
            box1.setAnchor(new Rectangle(50, 50, 400, 100));
            box1.setText("Slide one content");

            XSLFSlide slide2 = ppt.createSlide();
            XSLFTextBox box2 = slide2.createTextBox();
            box2.setAnchor(new Rectangle(50, 50, 400, 100));
            box2.setText("Slide two content");

            try (OutputStream out = Files.newOutputStream(file)) {
                ppt.write(out);
            }
        }
    }

    private void writePpt(Path file) throws Exception {
        try (HSLFSlideShow ppt = new HSLFSlideShow()) {
            HSLFSlide slide = ppt.createSlide();
            HSLFTextBox box = slide.createTextBox();
            box.setAnchor(new Rectangle(50, 50, 400, 100));
            box.setText("Hello ppt content");
            try (OutputStream out = Files.newOutputStream(file)) {
                ppt.write(out);
            }
        }
    }

    @Test
    void parsePdf_returnsPagesAndDetectsEmptyPage() throws Exception {
        Path file = dir.resolve("sample.pdf");
        writePdf(file);

        List<PageText> pages = parser.parse(file);

        assertThat(pages).hasSize(3);
        assertThat(pages.get(0).pageNo()).isEqualTo(1);
        assertThat(pages.get(0).text()).contains("Page one truncation error");
        assertThat(pages.get(1).pageNo()).isEqualTo(2);
        assertThat(pages.get(1).text()).isBlank();
        assertThat(pages.get(2).text()).contains("Short page");
        long empty = pages.stream().filter(p -> p.text().isBlank()).count();
        assertThat(empty).isEqualTo(1);
    }

    @Test
    void parsePptx_returnsOnePagePerSlide() throws Exception {
        Path file = dir.resolve("sample.pptx");
        writePptx(file);

        List<PageText> pages = parser.parse(file);

        assertThat(pages).hasSize(2);
        assertThat(pages.get(0).pageNo()).isEqualTo(1);
        assertThat(pages.get(0).text()).contains("Slide one content");
        assertThat(pages.get(1).text()).contains("Slide two content");
    }

    @Test
    void parsePpt_extractsSlideText() throws Exception {
        Path file = dir.resolve("sample.ppt");
        writePpt(file);

        List<PageText> pages = parser.parse(file);

        assertThat(pages).hasSize(1);
        assertThat(pages.get(0).text()).contains("Hello ppt content");
    }

    @Test
    void unsupportedExtension_throws() {
        Path file = dir.resolve("notes.docx");
        assertThatThrownBy(() -> parser.parse(file))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不支持的文件类型");
    }

}
