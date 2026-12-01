package cn.howxu.kubejshandcopy;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds recipe-producing JavaScript statements without treating the event wrapper as a recipe. */
public final class RecipeScriptBlocks {
    private static final Pattern EVENT_CALL = Pattern.compile(
            "^event\\.(?:recipes(?:\\.[A-Za-z_$][\\w$]*)*|shaped|shapeless|smelting|blasting|smoking|campfireCooking|stonecutting|smithing|custom|remove|removeAll|replaceInput|replaceOutput)\\s*\\(");
    private static final Pattern HELPER_CALL = Pattern.compile(
            "^(?!ServerEvents\\.|PlayerEvents\\.|ItemEvents\\.|BlockEvents\\.)[A-Za-z_$][\\w$]*(?:\\.[A-Za-z_$][\\w$]*)+\\s*\\(\\s*(?:event|e)\\s*[,)]");
    private static final Pattern EXPLICIT_ID = Pattern.compile(
            "\\.id\\s*\\(\\s*['\"]([a-z0-9_.-]+:[a-z0-9_./-]+)['\"]\\s*\\)");

    public record Block(int startLine, int endLine, String code, List<String> ids, String title) {
        public Block {
            ids = List.copyOf(ids);
        }

        public boolean matches(ResourceLocation id) {
            return ids.contains(id.toString());
        }
    }

    private RecipeScriptBlocks() {
    }

    public static List<Block> parse(List<String> lines) {
        List<Block> blocks = new ArrayList<>();
        int line = 0;
        while (line < lines.size()) {
            if (!isRecipeStart(lines.get(line))) {
                line++;
                continue;
            }
            int end = statementEnd(lines, line);
            String code = String.join("\n", lines.subList(line, end + 1));
            List<String> ids = extractIds(code);
            String title = ids.isEmpty() ? titleFrom(code, line + 1) : ids.getFirst();
            blocks.add(new Block(line + 1, end + 1, code, ids, title));
            line = end + 1;
        }
        return List.copyOf(blocks);
    }

    public static Block fromEditedCode(String code, int fallbackLine) {
        String normalized = code == null ? "" : code.replace("\r\n", "\n").replace('\r', '\n').strip();
        if (normalized.isBlank()) throw new IllegalArgumentException(PlayerText.tr("代码块不能为空。"));
        List<String> ids = extractIds(normalized);
        String title = ids.isEmpty() ? titleFrom(normalized, Math.max(1, fallbackLine)) : ids.getFirst();
        int endLine = Math.max(1, fallbackLine) + (int) normalized.lines().count() - 1;
        return new Block(Math.max(1, fallbackLine), endLine, normalized, ids, title);
    }

    public static int findById(List<Block> blocks, ResourceLocation id) {
        for (int index = 0; index < blocks.size(); index++) {
            if (blocks.get(index).matches(id)) return index;
        }
        return -1;
    }

    public static boolean hasRemovalForId(List<String> lines, ResourceLocation id) {
        String escapedId = Pattern.quote(id.toString());
        Pattern removal = Pattern.compile("event\\.remove\\s*\\(\\s*\\{[^}]*\\bid\\s*:\\s*['\"]"
                + escapedId + "['\"]", Pattern.DOTALL);
        return removal.matcher(String.join("\n", lines)).find();
    }

    private static boolean isRecipeStart(String line) {
        String text = stripLeading(line);
        if (text.isEmpty() || text.startsWith("//") || text.startsWith("/*") || text.startsWith("*")) return false;
        return EVENT_CALL.matcher(text).find() || HELPER_CALL.matcher(text).find();
    }

    private static int statementEnd(List<String> lines, int start) {
        int round = 0;
        int square = 0;
        int curly = 0;
        char quote = 0;
        boolean escaped = false;
        boolean lineComment = false;
        boolean blockComment = false;
        int lastScanned = start;
        for (int index = start; index < lines.size(); index++) {
            String text = lines.get(index);
            lineComment = false;
            for (int column = 0; column < text.length(); column++) {
                char ch = text.charAt(column);
                char next = column + 1 < text.length() ? text.charAt(column + 1) : 0;
                if (lineComment) break;
                if (blockComment) {
                    if (ch == '*' && next == '/') {
                        blockComment = false;
                        column++;
                    }
                    continue;
                }
                if (quote != 0) {
                    if (escaped) escaped = false;
                    else if (ch == '\\') escaped = true;
                    else if (ch == quote) quote = 0;
                    continue;
                }
                if (ch == '/' && next == '/') {
                    lineComment = true;
                    break;
                }
                if (ch == '/' && next == '*') {
                    blockComment = true;
                    column++;
                    continue;
                }
                if (ch == '\'' || ch == '"' || ch == '`') {
                    quote = ch;
                    continue;
                }
                switch (ch) {
                    case '(' -> round++;
                    case ')' -> round = Math.max(0, round - 1);
                    case '[' -> square++;
                    case ']' -> square = Math.max(0, square - 1);
                    case '{' -> curly++;
                    case '}' -> curly = Math.max(0, curly - 1);
                    case ';' -> {
                        if (round == 0 && square == 0 && curly == 0) return index;
                    }
                    default -> { }
                }
            }
            lastScanned = index;
            if (quote == '`') continue;
            if (quote == 0 && round == 0 && square == 0 && curly == 0) {
                int continuation = nextMeaningfulLine(lines, index + 1);
                if (continuation >= 0 && isChainContinuation(lines.get(continuation))) {
                    index = continuation - 1;
                } else {
                    return index;
                }
            }
        }
        return lastScanned;
    }

    private static int nextMeaningfulLine(List<String> lines, int from) {
        for (int index = from; index < lines.size(); index++) {
            String line = stripLeading(lines.get(index));
            if (line.isEmpty() || line.startsWith("//")) continue;
            return index;
        }
        return -1;
    }

    private static boolean isChainContinuation(String line) {
        String text = stripLeading(line);
        return text.startsWith(".") || text.startsWith("?.");
    }

    private static List<String> extractIds(String code) {
        List<String> ids = new ArrayList<>();
        Matcher matcher = EXPLICIT_ID.matcher(code);
        while (matcher.find()) {
            String id = matcher.group(1);
            if (!ids.contains(id)) ids.add(id);
        }
        return List.copyOf(ids);
    }

    private static String titleFrom(String code, int line) {
        String first = code.lines().findFirst().orElse("").trim();
        if (first.length() > 56) first = first.substring(0, 53) + "…";
        return PlayerText.tr("第 %s 行 · %s", line, first);
    }

    private static String stripLeading(String value) {
        return value == null ? "" : value.stripLeading();
    }
}
