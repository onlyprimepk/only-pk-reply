package com.buddyapps.autoreply.assistant;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.util.Base64;

import com.buddyapps.autoreply.ai.AiClient;
import com.buddyapps.autoreply.ai.AiStore;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Local, permission-respecting file conversation engine.
 * Extracts text from TXT/MD/CSV/JSON/XML, PDF (content streams), and Office
 * OOXML files (DOCX/XLSX/PPTX) using only the Android platform APIs; images are
 * passed to the configured vision-capable provider. Nothing is uploaded until
 * the user asks a question, and extraction failures are reported honestly.
 */
public final class FileIntelligence {
    private static final int MAX_TEXT = 24000;
    private static final int MAX_PROMPT = 14000;

    public static final class Doc {
        public Uri uri;
        public String name = "document";
        public String mime = "";
        public long size = -1;
        public String kind = "text";
        public String text = "";
        public String note = "";
        public String imageBase64 = "";
        public boolean supported = false;
        public boolean hasContent = false;
    }

    private FileIntelligence() { }

    public static Doc inspect(Context ctx, Uri uri) {
        Doc d = new Doc();
        d.uri = uri;
        ContentResolver cr = ctx.getContentResolver();
        try {
            d.mime = safeMime(cr.getType(uri));
            Cursor c = cr.query(uri, null, null, null, null);
            if (c != null) {
                try {
                    int ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    int si = c.getColumnIndex(OpenableColumns.SIZE);
                    if (ni >= 0 && !c.isNull(ni)) d.name = c.getString(ni);
                    if (si >= 0 && !c.isNull(si)) d.size = c.getLong(si);
                } finally {
                    c.close();
                }
            }
        } catch (Throwable ignored) { }
        if (d.name == null || d.name.trim().isEmpty() || "selected-file".equals(d.name)) {
            String last = uri == null ? "" : uri.getLastPathSegment();
            if (last != null && !last.trim().isEmpty()) d.name = last;
        }
        if (d.name == null || d.name.trim().isEmpty()) d.name = "selected-file";
        String lower = d.name.toLowerCase(Locale.ROOT);
        String pathLower = uri != null && uri.getPath() != null ? uri.getPath().toLowerCase(Locale.ROOT) : "";
        // Some content providers return a display name without extension; the URI path can still carry it.
        String ext = lower.contains(".") ? lower : (pathLower.contains(".") ? pathLower : lower);
        String mime = d.mime.toLowerCase(Locale.ROOT);

        try {
            if (mime.startsWith("image/") || matches(ext, ".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp")) {
                d.kind = "image";
                Bitmap bm = MediaIntelligence.decodeUri(ctx, uri);
                if (bm != null) {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    BitmapFactory.decodeStream(cr.openInputStream(uri), null, o);
                    d.note = "Image " + o.outWidth + "×" + o.outHeight + " · vision Q&A ready";
                    d.imageBase64 = MediaIntelligence.encodeBitmap(bm, 640, 72);
                    d.hasContent = !d.imageBase64.isEmpty();
                    d.supported = true;
                    bm.recycle();
                    if (!d.hasContent) d.note = "Image encode nahi ho payi (size/format too large).";
                } else {
                    d.note = "Image read nahi ho payi.";
                }
                return d;
            }
            if (ext.endsWith(".pdf") || mime.equals("application/pdf")) {
                d.kind = "pdf";
                byte[] bytes = readBytes(cr, uri, 8 * 1024 * 1024);
                d.text = extractPdf(bytes);
                d.supported = true;
                d.hasContent = !d.text.trim().isEmpty();
                d.note = d.hasContent ? "PDF text extracted locally" : "PDF scanned/image-based ya custom-encoded: text extract nahi ho paya.";
                return d;
            }
            if (ext.endsWith(".docx") || mime.contains("wordprocessingml")) {
                d.kind = "docx";
                d.text = extractOfficeZip(readBytes(cr, uri, 12 * 1024 * 1024), "docx");
                d.supported = true;
                d.hasContent = !d.text.trim().isEmpty();
                d.note = d.hasContent ? "DOCX text extracted locally" : "DOCX me readable text nahi mila.";
                return d;
            }
            if (ext.endsWith(".xlsx") || mime.contains("spreadsheetml")) {
                d.kind = "xlsx";
                d.text = extractOfficeZip(readBytes(cr, uri, 12 * 1024 * 1024), "xlsx");
                d.supported = true;
                d.hasContent = !d.text.trim().isEmpty();
                d.note = d.hasContent ? "XLSX cells extracted locally" : "XLSX me readable cells nahi mile.";
                return d;
            }
            if (ext.endsWith(".pptx") || mime.contains("presentationml")) {
                d.kind = "pptx";
                d.text = extractOfficeZip(readBytes(cr, uri, 12 * 1024 * 1024), "pptx");
                d.supported = true;
                d.hasContent = !d.text.trim().isEmpty();
                d.note = d.hasContent ? "PPTX slide text extracted locally" : "PPTX me readable slide text nahi mila.";
                return d;
            }
            if (mime.startsWith("text/") || matches(ext, ".txt", ".md", ".csv", ".json", ".xml", ".html", ".htm", ".log", ".js", ".java", ".py", ".kt", ".yaml", ".yml", ".ini", ".rtf")
                    || mime.equals("application/json") || mime.equals("application/xml")) {
                d.kind = ext.endsWith(".csv") || mime.equals("text/csv") ? "csv"
                        : ext.endsWith(".json") ? "json" : "text";
                d.text = readText(cr, uri, 900 * 1024);
                d.supported = true;
                d.hasContent = !d.text.trim().isEmpty();
                d.note = d.hasContent ? "Text extracted locally" : "File khali hai ya read nahi ho payi.";
                return d;
            }
            d.supported = false;
            d.note = "Unsupported format. Supported: PDF, TXT, MD, CSV, JSON, XML, DOCX, XLSX, PPTX, images.";
        } catch (Throwable t) {
            d.note = "File read error: " + t.getMessage();
        }
        return d;
    }

    private static boolean matches(String s, String... exts) {
        for (String e : exts) if (s.endsWith(e)) return true;
        return false;
    }

    private static String safeMime(String m) {
        return m == null ? "" : m.toLowerCase(Locale.ROOT);
    }

    private static byte[] readBytes(ContentResolver cr, Uri uri, int cap) throws Exception {
        InputStream in = cr.openInputStream(uri);
        if (in == null) return new byte[0];
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) {
                int take = Math.min(n, cap - total);
                if (take <= 0) break;
                out.write(buf, 0, take);
                total += take;
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static String readText(ContentResolver cr, Uri uri, int cap) throws Exception {
        return new String(readBytes(cr, uri, cap), "UTF-8").replace("\u0000", "");
    }

    // ------------------------------------------------------------------ OOXML (zip + XML)
    static String extractOfficeZip(byte[] zipBytes, String type) throws Exception {
        return extractOfficeZip(new ByteArrayInputStream(zipBytes), type);
    }

    private static String extractOfficeZip(InputStream raw, String type) throws Exception {
        StringBuilder out = new StringBuilder();
        List<String> shared = new ArrayList<String>();
        try {
            ZipInputStream zis = new ZipInputStream(raw);
            ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = zis.getNextEntry()) != null) {
                String n = e.getName().toLowerCase(Locale.ROOT);
                boolean want = false;
                if ("docx".equals(type)) want = n.equals("word/document.xml") || n.startsWith("word/header") || n.startsWith("word/footer");
                else if ("xlsx".equals(type)) want = n.equals("xl/sharedstrings.xml") || n.startsWith("xl/worksheets/sheet");
                else if ("pptx".equals(type)) want = n.startsWith("ppt/slides/slide");
                if (!want || e.isDirectory()) { zis.closeEntry(); continue; }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                int len;
                while ((len = zis.read(buf)) > 0 && bos.size() < 2 * 1024 * 1024) bos.write(buf, 0, len);
                zis.closeEntry();
                byte[] data = bos.toByteArray();
                if (data.length == 0) continue;

                if ("docx".equals(type)) {
                    parseXml(data, out, "w:t", "w:p");
                } else if ("pptx".equals(type)) {
                    parseXml(data, out, "a:t", "a:p");
                } else if (n.equals("xl/sharedstrings.xml")) {
                    parseXml(data, shared, "t", "si");
                } else if (n.startsWith("xl/worksheets/sheet")) {
                    parseXlsxSheet(data, shared, out);
                }
                if (out.length() > MAX_TEXT) break;
            }
        } finally {
            raw.close();
        }
        return out.toString().trim();
    }

    private static void parseXml(byte[] data, Object sink, String textTag, String endTag) throws Exception {
        XmlPullParser xp = XmlPullParserFactory.newInstance().newPullParser();
        xp.setInput(new ByteArrayInputStream(data), "UTF-8");
        int ev;
        while ((ev = xp.next()) != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.END_TAG && endTag.equals(xp.getName()) && sink instanceof StringBuilder) {
                ((StringBuilder) sink).append('\n');
            } else if (ev == XmlPullParser.START_TAG && textTag.equals(xp.getName())) {
                String v = xp.nextText();
                if (v != null && !v.isEmpty()) {
                    if (sink instanceof StringBuilder) ((StringBuilder) sink).append(v);
                    else if (sink instanceof List) ((List<String>) sink).add(v);
                }
            }
        }
    }

    private static void parseXlsxSheet(byte[] data, List<String> shared, StringBuilder out) throws Exception {
        XmlPullParser xp = XmlPullParserFactory.newInstance().newPullParser();
        xp.setInput(new ByteArrayInputStream(data), "UTF-8");
        StringBuilder row = new StringBuilder();
        String cellRef = "";
        String cellType = "";
        StringBuilder cellText = new StringBuilder();
        int depth = 0;
        int ev;
        while ((ev = xp.next()) != XmlPullParser.END_DOCUMENT) {
            String tag = xp.getName();
            if (ev == XmlPullParser.START_TAG) {
                depth++;
                if ("row".equals(tag)) { row.setLength(0); }
                else if ("c".equals(tag)) {
                    cellRef = attr(xp, "r");
                    cellType = attr(xp, "t");
                    cellText.setLength(0);
                } else if ("t".equals(tag) || "v".equals(tag)) {
                    String v = xp.nextText();
                    depth--;
                    if (v != null) cellText.append(v);
                    continue;
                }
            } else if (ev == XmlPullParser.END_TAG) {
                depth--;
                if ("c".equals(tag)) {
                    String v = cellText.toString().trim();
                    if ("s".equals(cellType)) {
                        try { v = shared.get(Integer.parseInt(v)); } catch (Throwable ignored) { }
                    }
                    if (!v.isEmpty()) {
                        if (row.length() > 0) row.append(" | ");
                        row.append(cellRef.isEmpty() ? "" : cellRef + ": ").append(v);
                    }
                } else if ("row".equals(tag) && row.length() > 0) {
                    out.append(row).append('\n');
                    if (out.length() > MAX_TEXT) return;
                }
            }
        }
    }

    private static String attr(XmlPullParser xp, String name) {
        for (int i = 0; i < xp.getAttributeCount(); i++) {
            if (name.equals(xp.getAttributeName(i))) return xp.getAttributeValue(i);
        }
        return "";
    }

    // ------------------------------------------------------------------ PDF (best effort, no external libs)
    static String extractPdf(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "";
        String raw = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
        StringBuilder out = new StringBuilder();
        int from = 0;
        int safety = 0;
        while (safety++ < 400) {
            int s = raw.indexOf("stream", from);
            if (s < 0) break;
            int e = raw.indexOf("endstream", s);
            if (e < 0) break;
            from = e + 9;
            int start = s + 6;
            if (start < raw.length() && raw.charAt(start) == '\r') start++;
            if (start < raw.length() && raw.charAt(start) == '\n') start++;
            int end = e;
            while (end > start && (raw.charAt(end - 1) == '\n' || raw.charAt(end - 1) == '\r')) end--;
            byte[] stream = raw.substring(start, end).getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
            byte[] inflated = inflate(stream);
            if (inflated == null) continue;
            String content = new String(inflated, java.nio.charset.StandardCharsets.ISO_8859_1);
            if (!content.contains("Tj") && !content.contains("TJ") && !content.contains(" Td")) continue;
            extractPdfOperators(content, out);
            if (out.length() > MAX_TEXT) break;
        }
        return out.toString().replaceAll("[ \\t]+", " ").replaceAll("(\\r?\\n){3,}", "\n\n").trim();
    }

    private static byte[] inflate(byte[] data) {
        try {
            InflaterInputStream iis = new InflaterInputStream(new ByteArrayInputStream(data), new Inflater());
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n, total = 0;
                while ((n = iis.read(buf)) > 0 && total < 1024 * 1024) { out.write(buf, 0, n); total += n; }
                return total > 0 ? out.toByteArray() : null;
            } finally {
                iis.close();
            }
        } catch (Throwable t) {
            return null;
        }
    }

    private static void extractPdfOperators(String s, StringBuilder out) {
        int i = 0, n = s.length();
        while (i < n && out.length() < MAX_TEXT) {
            char c = s.charAt(i);
            if (c == '(') {
                int j = i + 1, depth = 1;
                StringBuilder lit = new StringBuilder();
                while (j < n && depth > 0) {
                    char x = s.charAt(j);
                    if (x == '\\' && j + 1 < n) {
                        char nx = s.charAt(j + 1);
                        if (nx >= '0' && nx <= '7') {
                            int oct = 0, k = 0;
                            while (j + 1 < n && k < 3 && s.charAt(j + 1) >= '0' && s.charAt(j + 1) <= '7') {
                                oct = oct * 8 + (s.charAt(j + 1) - '0'); j++; k++;
                            }
                            lit.append((char) oct);
                        } else {
                            if (nx == 'n') lit.append('\n');
                            else if (nx == 'r') lit.append('\r');
                            else if (nx == 't') lit.append('\t');
                            else lit.append(nx);
                            j++;
                        }
                    } else if (x == '(') { depth++; lit.append(x); }
                    else if (x == ')') { depth--; if (depth > 0) lit.append(x); }
                    else lit.append(x);
                    j++;
                }
                String text = decodePdfString(lit.toString());
                // only append if this literal belongs to a text-showing operator
                String tail = j < n ? s.substring(j, Math.min(n, j + 12)) : "";
                if (tail.contains("Tj") || tail.contains("TJ") || tail.startsWith("'") || tail.startsWith("\"")) {
                    out.append(text).append(' ');
                }
                i = j;
            } else if (c == 'T' && i + 1 < n && (s.charAt(i + 1) == '*' || s.charAt(i + 1) == 'd' || s.charAt(i + 1) == 'D')) {
                out.append('\n');
                i += 2;
            } else {
                i++;
            }
        }
    }

    private static String decodePdfString(String s) {
        if (s.startsWith("\uFEFF") || (s.length() >= 2 && s.charAt(0) == 0)) {
            try {
                byte[] b = new byte[s.length()];
                for (int i = 0; i < s.length(); i++) b[i] = (byte) s.charAt(i);
                return new String(b, "UTF-16BE");
            } catch (Throwable ignored) { }
        }
        return s;
    }

    // ------------------------------------------------------------------ Conversation
    public static String answer(Context ctx, List<Doc> docs, String question) {
        AiStore st = new AiStore(ctx);
        if (!st.activeAiReady()) return "Koi AI provider configured nahi hai. AI Providers me key aur model add karein.";
        if (docs == null || docs.isEmpty()) return "Pehle file select karein.";

        StringBuilder context = new StringBuilder();
        JSONArray msgs = new JSONArray();
        int images = 0;
        for (int i = 0; i < docs.size(); i++) {
            Doc d = docs.get(i);
            if (!d.supported || !d.hasContent) continue;
            if ("image".equals(d.kind)) {
                if (images++ >= 4) continue;
                try {
                    JSONObject im = new JSONObject();
                    im.put("r", "u");
                    im.put("t", "Attached image [" + (i + 1) + "]: " + d.name);
                    im.put("img", d.imageBase64);
                    msgs.put(im);
                } catch (Throwable ignored) { }
            } else {
                int left = MAX_PROMPT - context.length();
                if (left <= 200) break;
                String body = d.text.length() > left ? d.text.substring(0, left) + "\n[truncated]" : d.text;
                context.append("\n--- FILE [").append(i + 1).append("] ").append(d.name)
                        .append(" (").append(d.kind).append(") ---\n").append(body).append('\n');
            }
        }
        if (context.length() == 0 && images == 0) {
            return "Selected files se readable content nahi mila. Supported: PDF (text), TXT, MD, CSV, JSON, XML, DOCX, XLSX, PPTX, images.";
        }
        try {
            JSONObject q = new JSONObject();
            q.put("r", "u");
            String ask = question == null || question.trim().isEmpty()
                    ? "Summarize these documents clearly, with key points."
                    : question.trim();
            q.put("t", (context.length() > 0 ? "Selected documents:\n" + context + "\n\n" : "")
                    + "Question: " + ask
                    + "\nAnswer in the language of the question. Refer to files by their [number] name. Never invent facts not present in the provided content.");
            msgs.put(q);
            AiClient.ReplyOutcome out = AiClient.replySync(st, msgs,
                    "You are OnlyPK File Assistant. Answer strictly from the provided file contents and visible images. "
                            + "If something is missing or truncated, say so honestly. Be clear and natural, never robotic.", 700);
            return out.ok ? out.text : "File analysis fail: " + out.error;
        } catch (Throwable t) {
            return "File analysis error: " + t.getMessage();
        }
    }
}
