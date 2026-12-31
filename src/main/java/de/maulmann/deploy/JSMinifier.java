package de.maulmann.deploy;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;

/**
 * Safe pure-Java in-memory JS minifier.
 *
 * <p>Strips single-line ({@code //}) and block ({@code /* *&#47;}) comments,
 * collapses horizontal whitespace, and drops blank lines while preserving
 * line breaks (for ASI), string literals, template literals (including
 * nested {@code ${...}} expressions), and regex literals.
 */
public class JSMinifier {

    private static final Set<String> REGEX_PREFIX_KEYWORDS = Set.of(
            "return", "throw", "case", "in", "of", "typeof", "void",
            "delete", "else", "do", "new", "yield", "await"
    );

    public static String minifyJS(String js) {
        if (js == null || js.isEmpty()) {
            return "";
        }

        int len = js.length();
        StringBuilder out = new StringBuilder(len);
        // Tracks brace depth inside template literal ${...} expressions.
        Deque<Integer> templateBraceStack = new ArrayDeque<>();
        int braceDepth = 0;

        boolean pendingSpace = false;
        boolean pendingNewline = false;
        boolean atLineStart = true;

        int i = 0;
        while (i < len) {
            char c = js.charAt(i);

            // Handle closing '}' that exits a template literal ${...} expression.
            if (c == '}' && !templateBraceStack.isEmpty() && braceDepth == templateBraceStack.peek()) {
                templateBraceStack.pop();
                pendingSpace = false;
                pendingNewline = false;
                out.append('}');
                atLineStart = false;
                i++;
                i = consumeTemplateLiteral(js, i, out, templateBraceStack, braceDepth);
                continue;
            }

            // Single- or double-quoted string literal: emit verbatim.
            if (c == '\'' || c == '"') {
                flushWhitespace(out, pendingNewline, pendingSpace, c);
                pendingSpace = false;
                pendingNewline = false;
                atLineStart = false;
                char quote = c;
                out.append(c);
                i++;
                while (i < len) {
                    char sc = js.charAt(i);
                    out.append(sc);
                    i++;
                    if (sc == '\\' && i < len) {
                        out.append(js.charAt(i));
                        i++;
                    } else if (sc == quote) {
                        break;
                    }
                }
                continue;
            }

            // Template literal: emit verbatim (and track ${...} expressions).
            if (c == '`') {
                flushWhitespace(out, pendingNewline, pendingSpace, c);
                pendingSpace = false;
                pendingNewline = false;
                atLineStart = false;
                out.append(c);
                i++;
                i = consumeTemplateLiteral(js, i, out, templateBraceStack, braceDepth);
                continue;
            }

            // Comments and regex literals starting with '/'
            if (c == '/') {
                if (i + 1 < len && js.charAt(i + 1) == '/') {
                    // Single-line comment: skip until newline (keep newline for ASI).
                    i += 2;
                    while (i < len && js.charAt(i) != '\n' && js.charAt(i) != '\r') {
                        i++;
                    }
                    continue;
                }
                if (i + 1 < len && js.charAt(i + 1) == '*') {
                    // Block comment: skip; emit newline if it spanned lines, else space if needed.
                    i += 2;
                    boolean hadNewline = false;
                    while (i + 1 < len && !(js.charAt(i) == '*' && js.charAt(i + 1) == '/')) {
                        char cc = js.charAt(i);
                        if (cc == '\n' || cc == '\r') {
                            hadNewline = true;
                        }
                        i++;
                    }
                    i = Math.min(i + 2, len);
                    if (hadNewline && !out.isEmpty()) {
                        pendingNewline = true;
                    } else if (!out.isEmpty() && !atLineStart) {
                        pendingSpace = true;
                    }
                    continue;
                }
                if (isRegexAllowed(out)) {
                    flushWhitespace(out, pendingNewline, pendingSpace, c);
                    pendingSpace = false;
                    pendingNewline = false;
                    atLineStart = false;
                    out.append('/');
                    i++;
                    boolean inCharClass = false;
                    while (i < len) {
                        char rc = js.charAt(i);
                        out.append(rc);
                        i++;
                        if (rc == '\\' && i < len) {
                            out.append(js.charAt(i));
                            i++;
                        } else if (rc == '[') {
                            inCharClass = true;
                        } else if (rc == ']') {
                            inCharClass = false;
                        } else if (rc == '/' && !inCharClass) {
                            break;
                        } else if (rc == '\n' || rc == '\r') {
                            break;
                        }
                    }
                    // Consume trailing regex flags (e.g. g, i, m, s, u, y, d, v)
                    while (i < len && isIdentPart(js.charAt(i))) {
                        out.append(js.charAt(i));
                        i++;
                    }
                    continue;
                }
            }

            // Newlines: collapse blank lines, keep one '\n' for ASI.
            if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < len && js.charAt(i + 1) == '\n') {
                    i++;
                }
                if (!out.isEmpty()) {
                    pendingNewline = true;
                }
                pendingSpace = false;
                atLineStart = true;
                i++;
                continue;
            }

            // Horizontal whitespace: collapse runs to a single space (trimmed at line boundaries).
            if (c == ' ' || c == '\t' || c == '\f') {
                if (!atLineStart && !out.isEmpty()) {
                    pendingSpace = true;
                }
                i++;
                continue;
            }

            flushWhitespace(out, pendingNewline, pendingSpace, c);
            pendingSpace = false;
            pendingNewline = false;
            atLineStart = false;

            if (c == '{') {
                braceDepth++;
            } else if (c == '}') {
                braceDepth = Math.max(0, braceDepth - 1);
            }

            out.append(c);
            i++;
        }

        return out.toString();
    }

    private static int consumeTemplateLiteral(String js, int start, StringBuilder out,
                                              Deque<Integer> templateBraceStack, int braceDepth) {
        int len = js.length();
        int i = start;
        while (i < len) {
            char tc = js.charAt(i);
            out.append(tc);
            i++;
            if (tc == '\\' && i < len) {
                out.append(js.charAt(i));
                i++;
            } else if (tc == '`') {
                return i;
            } else if (tc == '$' && i < len && js.charAt(i) == '{') {
                out.append('{');
                i++;
                templateBraceStack.push(braceDepth);
                return i;
            }
        }
        return i;
    }

    private static void flushWhitespace(StringBuilder out, boolean pendingNewline, boolean pendingSpace, char next) {
        if (out.isEmpty()) {
            return;
        }
        if (pendingNewline) {
            out.append('\n');
            return;
        }
        if (pendingSpace) {
            out.append(' ');
        }
    }

    private static boolean isRegexAllowed(StringBuilder out) {
        int idx = out.length() - 1;
        while (idx >= 0) {
            char ch = out.charAt(idx);
            if (ch == ' ' || ch == '\t' || ch == '\f') {
                idx--;
            } else {
                break;
            }
        }
        if (idx < 0) {
            return true;
        }
        char prev = out.charAt(idx);
        if ("(,=:[!&|?{};\n+-*%^~<>".indexOf(prev) >= 0) {
            return true;
        }
        if (isIdentPart(prev)) {
            int end = idx + 1;
            while (idx >= 0 && isIdentPart(out.charAt(idx))) {
                idx--;
            }
            String word = out.substring(idx + 1, end);
            return REGEX_PREFIX_KEYWORDS.contains(word);
        }
        return false;
    }

    private static boolean isIdentPart(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')
                || (ch >= '0' && ch <= '9') || ch == '_' || ch == '$';
    }

    public static byte[] minifyJSToBytes(File inputFile) throws IOException {
        String js = Files.readString(inputFile.toPath(), StandardCharsets.UTF_8);
        return minifyJS(js).getBytes(StandardCharsets.UTF_8);
    }
}
