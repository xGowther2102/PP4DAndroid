package com.pp4dandroid.xgowther2102;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.URLSpan;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight zero-dependency Markdown renderer for GitHub Release notes.
 */
public final class MarkdownRenderer {

    private static final int COL_HEADING_1 = Color.rgb(255, 255, 255);
    private static final int COL_HEADING_2 = Color.rgb(255, 224, 27);
    private static final int COL_HEADING_3 = Color.rgb(0, 212, 255);
    private static final int COL_BULLET    = Color.rgb(255, 224, 27);
    private static final int COL_QUOTE_BAR = Color.rgb(124, 121, 142);
    private static final int COL_QUOTE_TXT = Color.rgb(184, 181, 200);
    private static final int COL_DIVIDER   = Color.rgb(74, 74, 94);
    private static final int COL_CODE_FG   = Color.rgb(155, 231, 255);
    private static final int COL_CODE_BG   = Color.rgb(34, 34, 48);
    private static final int COL_BOLD_FG   = Color.rgb(250, 249, 252);
    private static final int COL_LINK_FG   = Color.rgb(0, 212, 255);

    private static final Pattern PAT_HEADING = Pattern.compile("^(#{1,6})\\s+(.+?)\\s*#*$");
    private static final Pattern PAT_HR      = Pattern.compile("^([-*_])(?:\\s*\\1){2,}\\s*$");
    private static final Pattern PAT_UL      = Pattern.compile("^(\\s*)[-*•+]\\s+(.+)$");
    private static final Pattern PAT_OL      = Pattern.compile("^(\\s*)(\\d+)\\.\\s+(.+)$");
    private static final Pattern PAT_QUOTE   = Pattern.compile("^>+\\s?(.*)$");
    private static final Pattern PAT_TABLE_SEP = Pattern.compile("^\\|?\\s*:?-{2,}:?\\s*(?:\\|\\s*:?-{2,}:?\\s*)+\\|?\\s*$");

    private MarkdownRenderer() {}

    public static CharSequence render(String markdown, float density) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        if (markdown == null || markdown.isEmpty()) return sb;

        String normalized = markdown.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);

        int indentQuote = Math.round(10f * density);
        int indentL1    = Math.round(12f * density);
        int indentL2    = Math.round(24f * density);
        int indentCode  = Math.round(8f * density);

        boolean inCodeBlock = false;
        boolean pendingGap = false;

        for (int i = 0; i < lines.length; i++) {
            String rawLine = lines[i];
            String trimmed = rawLine.trim();

            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock;
                if (!inCodeBlock && sb.length() > 0) {
                    pendingGap = true;
                }
                continue;
            }

            if (inCodeBlock) {
                if (pendingGap && sb.length() > 0) {
                    appendBlankSeparator(sb);
                }
                pendingGap = false;
                ensureNewline(sb);
                int start = sb.length();
                sb.append(rawLine);
                int end = sb.length();
                if (end > start) {
                    sb.setSpan(new TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new RelativeSizeSpan(0.90f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new ForegroundColorSpan(COL_CODE_FG), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new BackgroundColorSpan(COL_CODE_BG), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new LeadingMarginSpan.Standard(indentCode), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                continue;
            }

            if (trimmed.isEmpty()) {
                if (sb.length() > 0) {
                    pendingGap = true;
                }
                continue;
            }

            if (PAT_TABLE_SEP.matcher(trimmed).matches()) {
                continue;
            }

            if (PAT_HR.matcher(trimmed).matches()) {
                if (pendingGap && sb.length() > 0) {
                    appendBlankSeparator(sb);
                }
                pendingGap = false;
                ensureNewline(sb);
                int start = sb.length();
                sb.append("────────────────────────");
                int end = sb.length();
                sb.setSpan(new ForegroundColorSpan(COL_DIVIDER), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new RelativeSizeSpan(0.85f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }

            Matcher hm = PAT_HEADING.matcher(trimmed);
            if (hm.matches()) {
                int level = hm.group(1).length();
                String hText = hm.group(2);
                if (sb.length() > 0) {
                    appendBlankSeparator(sb);
                }
                pendingGap = false;
                ensureNewline(sb);
                int start = sb.length();
                appendInline(sb, hText);
                int end = sb.length();
                float size = level <= 1 ? 1.20f : (level == 2 ? 1.12f : 1.05f);
                int color = level <= 1 ? COL_HEADING_1 : (level == 2 ? COL_HEADING_2 : COL_HEADING_3);
                sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new RelativeSizeSpan(size), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                applyOuterColorPreservingInner(sb, start, end, color);
                continue;
            }

            if (pendingGap && sb.length() > 0) {
                appendBlankSeparator(sb);
            }
            pendingGap = false;

            Matcher qm = PAT_QUOTE.matcher(trimmed);
            if (qm.matches()) {
                ensureNewline(sb);
                int lineStart = sb.length();
                int barStart = sb.length();
                sb.append("│ ");
                sb.setSpan(new ForegroundColorSpan(COL_QUOTE_BAR), barStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                int txtStart = sb.length();
                appendInline(sb, qm.group(1).trim());
                int end = sb.length();
                if (end > txtStart) {
                    sb.setSpan(new StyleSpan(Typeface.ITALIC), txtStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    applyOuterColorPreservingInner(sb, txtStart, end, COL_QUOTE_TXT);
                }
                sb.setSpan(new LeadingMarginSpan.Standard(indentQuote, indentQuote + indentL1),
                        lineStart, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }

            Matcher ulm = PAT_UL.matcher(rawLine);
            if (ulm.matches()) {
                ensureNewline(sb);
                String leading = ulm.group(1);
                String body = ulm.group(2).trim();
                int depth = Math.min(2, leading.replace("\t", "  ").length() / 2);
                int firstMargin = depth > 0 ? Math.round(10f * density) : 0;
                int restMargin = depth > 0 ? indentL2 : indentL1;
                int lineStart = sb.length();
                int bStart = sb.length();
                sb.append(depth > 0 ? "◦ " : "• ");
                sb.setSpan(new ForegroundColorSpan(COL_BULLET), bStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new StyleSpan(Typeface.BOLD), bStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                appendInline(sb, body);
                sb.setSpan(new LeadingMarginSpan.Standard(firstMargin, restMargin),
                        lineStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }

            Matcher olm = PAT_OL.matcher(rawLine);
            if (olm.matches()) {
                ensureNewline(sb);
                String leading = olm.group(1);
                String num = olm.group(2);
                String body = olm.group(3).trim();
                int depth = Math.min(1, leading.replace("\t", "  ").length() / 2);
                int firstMargin = depth > 0 ? Math.round(10f * density) : 0;
                int restMargin = depth > 0 ? indentL2 + Math.round(6f * density) : indentL1 + Math.round(4f * density);
                int lineStart = sb.length();
                int nStart = sb.length();
                sb.append(num).append(". ");
                sb.setSpan(new ForegroundColorSpan(COL_HEADING_3), nStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new StyleSpan(Typeface.BOLD), nStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                appendInline(sb, body);
                sb.setSpan(new LeadingMarginSpan.Standard(firstMargin, restMargin),
                        lineStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }

            // Markdown table row (excluding header separator already skipped above)
            if (trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.length() > 2) {
                ensureNewline(sb);
                String inner = trimmed.substring(1, trimmed.length() - 1).trim();
                String[] cells = inner.split("\\|");
                for (int c = 0; c < cells.length; c++) {
                    if (c > 0) {
                        int sStart = sb.length();
                        sb.append("  ·  ");
                        sb.setSpan(new ForegroundColorSpan(COL_DIVIDER), sStart, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    appendInline(sb, cells[c].trim());
                }
                continue;
            }

            ensureNewline(sb);
            appendInline(sb, trimmed);
        }

        while (sb.length() > 0 && sb.charAt(sb.length() - 1) == '\n') {
            sb.delete(sb.length() - 1, sb.length());
        }
        return sb;
    }

    public static String toPlainPreview(String markdown) {
        if (markdown == null) return "";
        String normalized = markdown.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n");
        StringBuilder out = new StringBuilder();
        boolean inCode = false;
        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            if (t.startsWith("```")) {
                inCode = !inCode;
                continue;
            }
            if (inCode) {
                appendPreviewPiece(out, t);
                continue;
            }
            if (PAT_HR.matcher(t).matches() || PAT_TABLE_SEP.matcher(t).matches()) continue;
            Matcher hm = PAT_HEADING.matcher(t);
            if (hm.matches()) {
                t = hm.group(2);
            } else {
                Matcher qm = PAT_QUOTE.matcher(t);
                if (qm.matches()) t = qm.group(1).trim();
                Matcher ulm = PAT_UL.matcher(line);
                if (ulm.matches()) {
                    t = "• " + ulm.group(2).trim();
                } else {
                    Matcher olm = PAT_OL.matcher(line);
                    if (olm.matches()) {
                        t = olm.group(2) + ". " + olm.group(3).trim();
                    }
                }
            }
            String plain = stripInlineToPlain(t).trim();
            if (!plain.isEmpty()) {
                appendPreviewPiece(out, plain);
            }
            if (out.length() > 260) break;
        }
        return out.toString().replaceAll("\\s+", " ").trim();
    }

    private static void appendPreviewPiece(StringBuilder out, String piece) {
        if (out.length() > 0) {
            char last = out.charAt(out.length() - 1);
            if (piece.startsWith("•")) {
                out.append(' ');
            } else if (last == '.' || last == ':' || last == ';' || last == '!' || last == '?') {
                out.append(' ');
            } else {
                out.append(" · ");
            }
        }
        out.append(piece);
    }

    private static String stripInlineToPlain(String s) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        appendInline(sb, s);
        return sb.toString();
    }

    private static void applyOuterColorPreservingInner(SpannableStringBuilder sb, int start, int end, int color) {
        ForegroundColorSpan[] inner = sb.getSpans(start, end, ForegroundColorSpan.class);
        int[] innerStarts = new int[inner.length];
        int[] innerEnds = new int[inner.length];
        for (int i = 0; i < inner.length; i++) {
            innerStarts[i] = sb.getSpanStart(inner[i]);
            innerEnds[i] = sb.getSpanEnd(inner[i]);
        }
        sb.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        for (int i = 0; i < inner.length; i++) {
            if (innerStarts[i] >= start && innerEnds[i] <= end && innerStarts[i] < innerEnds[i]) {
                sb.removeSpan(inner[i]);
                sb.setSpan(inner[i], innerStarts[i], innerEnds[i], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }

    private static void ensureNewline(SpannableStringBuilder sb) {
        if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
            sb.append('\n');
        }
    }

    private static void appendBlankSeparator(SpannableStringBuilder sb) {
        ensureNewline(sb);
        int start = sb.length();
        sb.append('\n');
        sb.setSpan(new RelativeSizeSpan(0.45f), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static void appendInline(SpannableStringBuilder sb, String s) {
        if (s == null || s.isEmpty()) return;
        int n = s.length();
        int i = 0;
        while (i < n) {
            char ch = s.charAt(i);

            // Escaped markdown punctuation
            if (ch == '\\' && i + 1 < n) {
                char next = s.charAt(i + 1);
                if ("\\`*_{}[]()#+-.!~|".indexOf(next) >= 0) {
                    sb.append(next);
                    i += 2;
                    continue;
                }
            }

            // Inline code `...`
            if (ch == '`') {
                int close = s.indexOf('`', i + 1);
                if (close > i + 1) {
                    int start = sb.length();
                    sb.append(s, i + 1, close);
                    int end = sb.length();
                    sb.setSpan(new TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new RelativeSizeSpan(0.92f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new ForegroundColorSpan(COL_CODE_FG), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new BackgroundColorSpan(COL_CODE_BG), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = close + 1;
                    continue;
                }
            }

            // Link [label](url)
            if (ch == '[') {
                int closeBracket = findClosingBracket(s, i + 1);
                if (closeBracket > i + 1 && closeBracket + 1 < n && s.charAt(closeBracket + 1) == '(') {
                    int closeParen = s.indexOf(')', closeBracket + 2);
                    if (closeParen > closeBracket + 2) {
                        String label = s.substring(i + 1, closeBracket);
                        String url = s.substring(closeBracket + 2, closeParen).trim();
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            int start = sb.length();
                            appendInline(sb, label);
                            int end = sb.length();
                            if (end > start) {
                                sb.setSpan(new URLSpan(url), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                                sb.setSpan(new ForegroundColorSpan(COL_LINK_FG), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                            }
                            i = closeParen + 1;
                            continue;
                        }
                    }
                }
            }

            // Bold **...** or __...__
            if ((ch == '*' || ch == '_') && i + 1 < n && s.charAt(i + 1) == ch) {
                if (ch == '_' && !isWordBoundaryOpen(s, i)) {
                    sb.append(ch);
                    i++;
                    continue;
                }
                String delim = ch == '*' ? "**" : "__";
                int close = findDelimEnd(s, i + 2, delim, ch == '_');
                if (close > i + 2) {
                    int start = sb.length();
                    appendInline(sb, s.substring(i + 2, close));
                    int end = sb.length();
                    if (end > start) {
                        sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        applyOuterColorPreservingInner(sb, start, end, COL_BOLD_FG);
                    }
                    i = close + 2;
                    continue;
                }
            }

            // Strikethrough ~~...~~
            if (ch == '~' && i + 1 < n && s.charAt(i + 1) == '~') {
                int close = s.indexOf("~~", i + 2);
                if (close > i + 2) {
                    int start = sb.length();
                    appendInline(sb, s.substring(i + 2, close));
                    int end = sb.length();
                    if (end > start) {
                        sb.setSpan(new StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    i = close + 2;
                    continue;
                }
            }

            // Italic *...* or _..._
            if ((ch == '*' || ch == '_') && i + 1 < n && !Character.isWhitespace(s.charAt(i + 1))) {
                if (ch == '_' && !isWordBoundaryOpen(s, i)) {
                    sb.append(ch);
                    i++;
                    continue;
                }
                int close = findSingleItalicEnd(s, i + 1, ch);
                if (close > i + 1) {
                    int start = sb.length();
                    appendInline(sb, s.substring(i + 1, close));
                    int end = sb.length();
                    if (end > start) {
                        sb.setSpan(new StyleSpan(Typeface.ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    i = close + 1;
                    continue;
                }
            }

            sb.append(ch);
            i++;
        }
    }

    private static int findClosingBracket(String s, int from) {
        for (int i = from; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                i++;
                continue;
            }
            if (c == ']') return i;
            if (c == '[') return -1;
        }
        return -1;
    }

    private static boolean isWordBoundaryOpen(String s, int idx) {
        if (idx <= 0) return true;
        return !Character.isLetterOrDigit(s.charAt(idx - 1));
    }

    private static boolean isWordBoundaryClose(String s, int idxAfterDelim) {
        if (idxAfterDelim >= s.length()) return true;
        return !Character.isLetterOrDigit(s.charAt(idxAfterDelim));
    }

    private static int findDelimEnd(String s, int from, String delim, boolean boundaryRequired) {
        int idx = from;
        while (idx < s.length()) {
            int pos = s.indexOf(delim, idx);
            if (pos < 0) return -1;
            if (pos > from && !Character.isWhitespace(s.charAt(pos - 1))) {
                if (!boundaryRequired && delim.equals("**") && from < s.length() && s.charAt(from) == '*') {
                    while (pos + 2 < s.length() && s.charAt(pos + 2) == '*') {
                        pos++;
                    }
                }
                if (!boundaryRequired || isWordBoundaryClose(s, pos + delim.length())) {
                    return pos;
                }
            }
            idx = pos + 1;
        }
        return -1;
    }

    private static int findSingleItalicEnd(String s, int from, char delim) {
        for (int i = from; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                i++;
                continue;
            }
            if (c == '`') {
                int endCode = s.indexOf('`', i + 1);
                if (endCode > i) i = endCode;
                continue;
            }
            if (c == delim) {
                if (i + 1 < s.length() && s.charAt(i + 1) == delim) {
                    i++;
                    continue;
                }
                if (Character.isWhitespace(s.charAt(i - 1))) continue;
                if (delim == '_' && !isWordBoundaryClose(s, i + 1)) continue;
                return i;
            }
        }
        return -1;
    }
}
