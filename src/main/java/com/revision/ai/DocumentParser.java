package com.revision.ai;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSlide;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTable;
import org.apache.poi.hslf.usermodel.HSLFTableCell;
import org.apache.poi.hslf.usermodel.HSLFTextShape;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTable;
import org.apache.poi.xslf.usermodel.XSLFTableCell;
import org.apache.poi.xslf.usermodel.XSLFTableRow;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
public class DocumentParser {

    public List<PageText> parse(Path path) throws IOException {
        String ext = extensionOf(path);
        List<PageText> pages = switch (ext) {
            case "pdf" -> parsePdf(path);
            case "pptx" -> parsePptx(path);
            case "ppt" -> parsePpt(path);
            default -> throw new IllegalArgumentException("不支持的文件类型：" + ext);
        };
        long empty = pages.stream().filter(p -> p.text() == null || p.text().isBlank()).count();
        log.info("parseDocument ext={}, pages={}, emptyPages={}", ext, pages.size(), empty);
        return pages;
    }

    private List<PageText> parsePdf(Path path) throws IOException {
        List<PageText> pages = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(path.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            int total = doc.getNumberOfPages();
            for (int i = 1; i <= total; i++) {
                stripper.setStartPage(i);
                stripper.setEndPage(i);
                pages.add(new PageText(i, stripper.getText(doc)));
            }
        }
        return pages;
    }

    private List<PageText> parsePptx(Path path) throws IOException {
        List<PageText> pages = new ArrayList<>();
        try (InputStream in = Files.newInputStream(path);
             XMLSlideShow ppt = new XMLSlideShow(in)) {
            int pageNo = 1;
            for (XSLFSlide slide : ppt.getSlides()) {
                StringBuilder sb = new StringBuilder();
                for (XSLFShape shape : slide.getShapes()) {
                    if (shape instanceof XSLFTextShape textShape) {
                        append(sb, textShape.getText());
                    } else if (shape instanceof XSLFTable table) {
                        for (XSLFTableRow row : table.getRows()) {
                            for (XSLFTableCell cell : row.getCells()) {
                                append(sb, cell.getText());
                            }
                        }
                    }
                }
                pages.add(new PageText(pageNo++, sb.toString()));
            }
        }
        return pages;
    }

    private List<PageText> parsePpt(Path path) throws IOException {
        List<PageText> pages = new ArrayList<>();
        try (InputStream in = Files.newInputStream(path);
             HSLFSlideShow ppt = new HSLFSlideShow(in)) {
            int pageNo = 1;
            for (HSLFSlide slide : ppt.getSlides()) {
                StringBuilder sb = new StringBuilder();
                for (HSLFShape shape : slide.getShapes()) {
                    if (shape instanceof HSLFTextShape textShape) {
                        append(sb, textShape.getText());
                    } else if (shape instanceof HSLFTable table) {
                        for (int r = 0; r < table.getNumberOfRows(); r++) {
                            for (int c = 0; c < table.getNumberOfColumns(); c++) {
                                append(sb, table.getCell(r, c).getText());
                            }
                        }
                    }
                }
                pages.add(new PageText(pageNo++, sb.toString()));
            }
        }
        return pages;
    }

    private void append(StringBuilder sb, String text) {
        if (text != null && !text.isBlank()) {
            sb.append(text).append('\n');
        }
    }

    private String extensionOf(Path path) {
        String name = path.getFileName().toString().toLowerCase();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1);
    }

}
