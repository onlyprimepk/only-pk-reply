package com.buddyapps.autoreply.assistant;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Deterministic on-device checks for extraction, language mapping and required options. */
public final class SelfTest {
    private static String lastFileDebug = "";

    private SelfTest() { }

    public static String run(Context ctx) {
        StringBuilder report = new StringBuilder();
        int pass = 0, fail = 0;

        pass += check(report, "PDF Flate text extraction",
                FileIntelligence.extractPdf(syntheticPdf("Hello ONLY PK")).contains("Hello ONLY PK"));
        pass += check(report, "DOCX OOXML extraction",
                safeOffice("docx", "word/document.xml",
                        "<w:document><w:body><w:p><w:r><w:t>Namaste ONLY PK</w:t></w:r></w:p></w:body></w:document>")
                        .contains("Namaste ONLY PK"));
        pass += check(report, "XLSX shared strings + cells",
                officeExtract(xlsxBytes(), "xlsx").contains("Proton Mercury"));
        pass += check(report, "PPTX slide text",
                safeOffice("pptx", "ppt/slides/slide1.xml",
                        "<p:sld><p:sp><a:p><a:r><a:t>Jarvis Slide</a:t></a:r></a:p></p:sp></p:sld>")
                        .contains("Jarvis Slide"));
        boolean txtOk = tempFileCheck(ctx, "onlypk-test.txt",
                "Hello file conversation", "Hello file conversation");
        pass += check(report, "TXT file URI inspection", txtOk);
        if (!txtOk) report.append("   ↳ ").append(lastFileDebug).append('\n');
        boolean pdfFileOk = tempFileCheck(ctx, "onlypk-test.pdf",
                syntheticPdf("File PDF OK"), "File PDF OK");
        pass += check(report, "PDF file URI inspection", pdfFileOk);
        if (!pdfFileOk) report.append("   ↳ ").append(lastFileDebug).append('\n');
        boolean docxFileOk = tempFileCheck(ctx, "onlypk-test.docx",
                officeBytes("word/document.xml",
                        "<w:document><w:body><w:p><w:r><w:t>File DOCX OK</w:t></w:r></w:p></w:body></w:document>"),
                "File DOCX OK");
        pass += check(report, "DOCX file URI inspection", docxFileOk);
        if (!docxFileOk) report.append("   ↳ ").append(lastFileDebug).append('\n');
        pass += check(report, "Hindi/Bhojpuri TTS locale",
                "hi".equals(AssistantVoice.localeForPref("Bhojpuri", "").getLanguage()));
        pass += check(report, "Nepali TTS locale",
                "ne".equals(AssistantVoice.localeForPref("Nepali", "").getLanguage()));
        pass += check(report, "Automatic Devanagari detection",
                "hi".equals(AssistantVoice.localeForPref("Automatic", "कैसे हो").getLanguage()));
        java.util.List<String> langs = java.util.Arrays.asList(AssistantStore.LANGUAGES);
        pass += check(report, "Multilingual options",
                langs.contains("Hindi") && langs.contains("Hinglish") && langs.contains("Bhojpuri")
                        && langs.contains("Nepali") && langs.contains("English"));
        pass += check(report, "Six original character styles", AssistantStore.CHARACTERS.length >= 6);
        pass += check(report, "Jarvis personality available",
                java.util.Arrays.asList(com.buddyapps.autoreply.ai.AiStore.PERSONALITIES).contains("Jarvis"));
        QuickCommands.Result battery = QuickCommands.run(ctx, "battery status");
        pass += check(report, "Quick command battery parsing",
                battery.handled && battery.message.contains("Battery"));
        pass += check(report, "Honest call-assistant reply",
                QuickCommands.run(ctx, "answer my call").message.contains("secretly"));
        pass += check(report, "ReplyBrain blocks OTP/sensitive",
                com.buddyapps.autoreply.ReplyBrain.decide(ctx, "com.whatsapp", "SelfTest",
                        "My OTP is 123456", "selftest_sensitive", null).action
                        .equals(com.buddyapps.autoreply.ReplyBrain.ACTION_SKIP));
        pass += check(report, "ReplyBrain rejects empty message",
                com.buddyapps.autoreply.ReplyBrain.decide(ctx, "com.whatsapp", "",
                        "   ", "selftest_empty", null).action
                        .equals(com.buddyapps.autoreply.ReplyBrain.ACTION_SKIP));
        pass += check(report, "Reply normalizer + language",
                "Hello PK".equals(com.buddyapps.autoreply.ReplyEngine.normalizeReply("  Hello   PK  ", 100))
                        && "hindi".equals(com.buddyapps.autoreply.ReplyEngine.detectLanguage("कैसे हो", "")));

        int checks = 18;
        fail = checks - pass;
        return "ONLY PK Diagnostics: " + pass + "/" + checks + " passed\n" + report.toString();
    }

    private static int check(StringBuilder b, String name, boolean ok) {
        b.append(ok ? "✅ PASS · " : "❌ FAIL · ").append(name).append('\n');
        return ok ? 1 : 0;
    }

    private static byte[] syntheticPdf(String text) {
        byte[] content = ("BT /F1 12 Tf (" + text + ") Tj ET\n").getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        Deflater d = new Deflater();
        d.setInput(content);
        d.finish();
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        byte[] buf = new byte[256];
        while (!d.finished()) {
            int n = d.deflate(buf);
            if (n <= 0) break;
            compressed.write(buf, 0, n);
        }
        d.end();
        StringBuilder pdf = new StringBuilder();
        pdf.append("%PDF-1.4\n1 0 obj<</Length ").append(compressed.size())
                .append(" /Filter /FlateDecode>>stream\n");
        pdf.append(new String(compressed.toByteArray(), java.nio.charset.StandardCharsets.ISO_8859_1));
        pdf.append("\nendstream endobj\n%%EOF\n");
        return pdf.toString().getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    private static boolean tempFileCheck(Context ctx, String name, String content, String expected) {
        try {
            return tempFileCheck(ctx, name, content.getBytes("UTF-8"), expected);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean tempFileCheck(Context ctx, String name, byte[] bytes, String expected) {
        java.io.File f = null;
        try {
            f = new java.io.File(ctx.getCacheDir(), name);
            java.io.FileOutputStream out = new java.io.FileOutputStream(f);
            out.write(bytes);
            out.close();
            FileIntelligence.Doc d = FileIntelligence.inspect(ctx, android.net.Uri.fromFile(f));
            boolean ok = d.supported && d.hasContent && d.text != null && d.text.contains(expected);
            lastFileDebug = "uri=" + android.net.Uri.fromFile(f) + " name=" + d.name
                    + " mime=" + d.mime + " kind=" + d.kind
                    + " supported=" + d.supported + " content=" + d.hasContent
                    + " len=" + (d.text == null ? -1 : d.text.length()) + " note=" + d.note;
            return ok;
        } catch (Throwable t) {
            lastFileDebug = t.getClass().getSimpleName() + ": " + t.getMessage();
            return false;
        } finally {
            if (f != null) try { f.delete(); } catch (Throwable ignored) { }
        }
    }

    private static byte[] xlsxBytes() {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ZipOutputStream zos = new ZipOutputStream(bos);
            zos.putNextEntry(new ZipEntry("xl/sharedStrings.xml"));
            zos.write(("<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                    + "<si><t>Proton Mercury</t></si></sst>").getBytes("UTF-8"));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            zos.write(("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                    + "<sheetData><row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c></row></sheetData></worksheet>")
                    .getBytes("UTF-8"));
            zos.closeEntry();
            zos.close();
            return bos.toByteArray();
        } catch (Throwable t) {
            return new byte[0];
        }
    }

    private static byte[] officeBytes(String entry, String xml) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ZipOutputStream zos = new ZipOutputStream(bos);
            zos.putNextEntry(new ZipEntry(entry));
            zos.write(xml.getBytes("UTF-8"));
            zos.closeEntry();
            zos.close();
            return bos.toByteArray();
        } catch (Throwable t) {
            return new byte[0];
        }
    }

    private static String safeOffice(String type, String entry, String xml) {
        return officeExtract(officeBytes(entry, xml), type);
    }

    private static String officeExtract(byte[] bytes, String type) {
        try {
            return FileIntelligence.extractOfficeZip(bytes, type);
        } catch (Throwable t) {
            return "ERROR: " + t.getMessage();
        }
    }
}
