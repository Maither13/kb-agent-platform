package com.kbplatform.biz.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

@Component
public class DocumentTextExtractor {

    public String extract(Path filePath, String fileType) throws IOException {
        String ext = fileType == null ? "" : fileType.toLowerCase(Locale.ROOT);
        return switch (ext) {
            case "md", "txt" -> Files.readString(filePath, StandardCharsets.UTF_8);
            case "pdf" -> extractPdf(filePath);
            case "docx" -> extractDocx(filePath);
            default -> throw new IllegalArgumentException("暂不支持的文件类型: " + ext + "（支持 pdf / docx / md / txt）");
        };
    }

    private String extractPdf(Path filePath) throws IOException {
        try (PDDocument doc = Loader.loadPDF(filePath.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            StringBuilder sb = new StringBuilder();
            int pages = doc.getNumberOfPages();
            for (int p = 1; p <= pages; p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                if (p > 1) sb.append("\n\f\n");
                sb.append(stripper.getText(doc));
            }
            return sb.toString();
        }
    }

    private String extractDocx(Path filePath) throws IOException {
        try (InputStream in = Files.newInputStream(filePath);
             XWPFDocument doc = new XWPFDocument(in);
             XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
            return extractor.getText();
        }
    }
}
