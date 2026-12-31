package de.maulmann.deploy;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.regex.Pattern;

/**
 * Pure-Java in-memory CSS minifier (replaces unmaintained YUI Compressor).
 *
 * <p>Strips comments, collapses redundant whitespace, preserves quoted strings,
 * {@code calc()} operator spacing, and {@code @media ... and (...)} spacing,
 * and applies safe byte-saving post-processing passes.
 */
public class CSSMinifier {

    private static final Pattern LEADING_ZERO_PATTERN = Pattern.compile("(?<=[: ,(\\-])0(\\.\\d+)");
    private static final Pattern HEX_COLOR_PATTERN = Pattern.compile("#([0-9a-fA-F])\\1([0-9a-fA-F])\\2([0-9a-fA-F])\\3\\b");
    private static final Pattern ZERO_UNIT_PATTERN = Pattern.compile("(?<=[: ,(\\-])0(px|em|rem|pt|in|cm|mm)\\b");

    public static String minifyCSS(String css) {
        if (css == null || css.isEmpty()) {
            return "";
        }

        int len = css.length();
        StringBuilder out = new StringBuilder(len);
        boolean pendingSpace = false;
        int braceDepth = 0;

        int i = 0;
        while (i < len) {
            char c = css.charAt(i);

            // Quoted string literals: emit verbatim
            if (c == '\'' || c == '"') {
                if (pendingSpace && shouldEmitSpaceBefore(out, c)) {
                    out.append(' ');
                }
                pendingSpace = false;
                char quote = c;
                out.append(c);
                i++;
                while (i < len) {
                    char sc = css.charAt(i);
                    out.append(sc);
                    i++;
                    if (sc == '\\' && i < len) {
                        out.append(css.charAt(i));
                        i++;
                    } else if (sc == quote) {
                        break;
                    }
                }
                continue;
            }

            // Block comments: strip outside strings
            if (c == '/' && i + 1 < len && css.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < len && !(css.charAt(i) == '*' && css.charAt(i + 1) == '/')) {
                    i++;
                }
                i = Math.min(i + 2, len);
                if (!out.isEmpty() && !Character.isWhitespace(out.charAt(out.length() - 1))) {
                    pendingSpace = true;
                }
                continue;
            }

            // Whitespace runs: defer emitting a single space
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n' || c == '\f') {
                pendingSpace = !out.isEmpty();
                i++;
                continue;
            }

            // Punctuation that absorbs surrounding whitespace
            if (c == '{' || c == '}' || c == ';' || c == ',' || c == '>' || c == '~') {
                pendingSpace = false;
                if (c == ';') {
                    out.append(c);
                } else {
                    if (c == '}' && !out.isEmpty() && out.charAt(out.length() - 1) == ';') {
                        out.setLength(out.length() - 1);
                    }
                    out.append(c);
                    if (c == '{') {
                        braceDepth++;
                    } else if (c == '}') {
                        braceDepth = Math.max(0, braceDepth - 1);
                    }
                }
                i++;
                continue;
            }

            if (c == ':') {
                // Only trim space before ':' inside declarations (e.g. "color : red");
                // preserve descendant pseudo-class selectors like ".parent :first-child".
                if (pendingSpace) {
                    boolean looksLikeSelector = braceDepth == 0 || isInSelectorBlock(out);
                    if (!looksLikeSelector) {
                        pendingSpace = false;
                    } else if (shouldEmitSpaceBefore(out, c)) {
                        out.append(' ');
                        pendingSpace = false;
                    } else {
                        pendingSpace = false;
                    }
                }
                out.append(c);
                i++;
                continue;
            }

            if (c == ')') {
                pendingSpace = false;
                out.append(c);
                i++;
                continue;
            }

            if (c == '(') {
                // Preserve space before '(' so "@media screen and (max-width: 780px)" stays valid.
                if (pendingSpace && shouldEmitSpaceBefore(out, c)) {
                    out.append(' ');
                }
                pendingSpace = false;
                out.append(c);
                i++;
                continue;
            }

            if (pendingSpace && shouldEmitSpaceBefore(out, c)) {
                out.append(' ');
            }
            pendingSpace = false;
            out.append(c);
            i++;
        }

        // Apply post-processing passes strictly outside quoted strings
        return postProcessOutsideStrings(out.toString());
    }

    private static boolean shouldEmitSpaceBefore(StringBuilder out, char next) {
        if (out.isEmpty()) {
            return false;
        }
        char prev = out.charAt(out.length() - 1);
        if (prev == '{' || prev == '}' || prev == ';' || prev == ',' || prev == '>' || prev == '~' || prev == ':' || prev == '(') {
            return false;
        }
        return true;
    }

    private static boolean isInSelectorBlock(StringBuilder out) {
        // Inside a rule/media block, a token before ':' is a selector if a selector marker
        // ('.', '#', '[', ']', '>') appeared since the last '{', '}', or ';'.
        for (int idx = out.length() - 1; idx >= 0; idx--) {
            char ch = out.charAt(idx);
            if (ch == '{' || ch == '}' || ch == ';') {
                return false;
            }
            if (ch == '.' || ch == '#' || ch == '[' || ch == ']' || ch == '>') {
                return true;
            }
        }
        return true;
    }

    private static String postProcessOutsideStrings(String css) {
        StringBuilder result = new StringBuilder(css.length());
        int len = css.length();
        int segStart = 0;
        int i = 0;

        while (i < len) {
            char c = css.charAt(i);
            if (c == '\'' || c == '"') {
                if (i > segStart) {
                    result.append(postProcessSegment(css.substring(segStart, i)));
                }
                char quote = c;
                int strStart = i;
                i++;
                while (i < len) {
                    char sc = css.charAt(i);
                    i++;
                    if (sc == '\\' && i < len) {
                        i++;
                    } else if (sc == quote) {
                        break;
                    }
                }
                result.append(css, strStart, i);
                segStart = i;
            } else {
                i++;
            }
        }

        if (segStart < len) {
            result.append(postProcessSegment(css.substring(segStart)));
        }

        return result.toString();
    }

    private static String postProcessSegment(String segment) {
        String s = LEADING_ZERO_PATTERN.matcher(segment).replaceAll("$1");
        s = HEX_COLOR_PATTERN.matcher(s).replaceAll("#$1$2$3");
        s = ZERO_UNIT_PATTERN.matcher(s).replaceAll("0");
        return s.replace(";}", "}");
    }

    public static byte[] minifyCSSToBytes(File inputFile) throws IOException {
        String css = Files.readString(inputFile.toPath(), StandardCharsets.UTF_8);
        return minifyCSS(css).getBytes(StandardCharsets.UTF_8);
    }
}
