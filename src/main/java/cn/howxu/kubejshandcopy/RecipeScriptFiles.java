package cn.howxu.kubejshandcopy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;
import java.util.Collection;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.stream.Stream;

public final class RecipeScriptFiles {
    public record Document(Path path, String text, List<String> lines, boolean exists) {
        public Document {
            Objects.requireNonNull(path);
            Objects.requireNonNull(text);
            lines = List.copyOf(lines);
        }
    }

    public record InsertResult(Document document, int insertedLineCount, int nextLine, Path backupPath) {
    }

    public record EditResult(Document document, Path backupPath) {
    }

    private RecipeScriptFiles() {
    }

    public static List<Path> listScripts(Path gameDirectory) throws IOException {
        Path scripts = gameDirectory.toAbsolutePath().normalize().resolve("kubejs").resolve("server_scripts");
        if (Files.notExists(scripts)) return List.of();
        if (!Files.isDirectory(scripts)) throw new IOException("kubejs/server_scripts 不是目录。");
        Comparator<Path> order = Comparator.comparing(
                (Path path) -> scripts.relativize(path).toString(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(path -> scripts.relativize(path).toString());
        try (var paths = Files.walk(scripts)) {
            return paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".js"))
                    .map(path -> path.toAbsolutePath().normalize())
                    .sorted(order)
                    .toList();
        } catch (UncheckedIOException exception) {
            throw exception.getCause();
        }
    }

    public static Path resolve(Path gameDirectory, String userPath) {
        String value = userPath == null ? "" : userPath.trim();
        if (value.length() > 1 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length() - 1).trim();
        }
        if (value.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("请填写目标脚本路径。"));
        Path entered = Path.of(value);
        if (entered.getFileName() == null
                || !entered.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".js")) {
            throw new IllegalArgumentException(PlayerText.tr("目标文件必须是 .js 脚本。"));
        }
        if (entered.isAbsolute()) return entered.toAbsolutePath().normalize();

        Path scripts = gameDirectory.toAbsolutePath().normalize().resolve("kubejs").resolve("server_scripts");
        if (entered.getNameCount() > 2
                && entered.getName(0).toString().equalsIgnoreCase("kubejs")
                && entered.getName(1).toString().equalsIgnoreCase("server_scripts")) {
            entered = entered.subpath(2, entered.getNameCount());
        } else if (entered.getNameCount() > 1
                && entered.getName(0).toString().equalsIgnoreCase("server_scripts")) {
            entered = entered.subpath(1, entered.getNameCount());
        }
        Path resolved = scripts.resolve(entered).normalize();
        if (!resolved.startsWith(scripts)) {
            throw new IllegalArgumentException(PlayerText.tr("相对路径应位于 kubejs/server_scripts 内；其他位置请填写完整绝对路径。"));
        }
        return resolved;
    }

    public static Document read(Path path) throws IOException {
        Path absolute = path.toAbsolutePath().normalize();
        if (Files.isSymbolicLink(absolute) || Files.exists(absolute)) {
            absolute = absolute.toRealPath();
            if (!Files.isRegularFile(absolute)) throw new IOException("目标路径不是普通脚本文件。");
            String text = Files.readString(absolute, StandardCharsets.UTF_8);
            return new Document(absolute, text, logicalLines(text), true);
        }
        return new Document(absolute, "", List.of(), false);
    }

    /**
     * Returns an insertion line that is not inside an existing recipe statement. Inserting before the
     * closing line of a multi-line {@code event.custom({...})} would nest the new statements inside that
     * object literal and make the whole script fail to parse.
     */
    public static int safeInsertLine(List<String> lines, int selectedLine) {
        int insertLine = selectedLine;
        for (RecipeScriptBlocks.Block block : RecipeScriptBlocks.parse(lines)) {
            if (selectedLine > block.startLine() && selectedLine <= block.endLine()) {
                insertLine = Math.max(insertLine, block.endLine() + 1);
            }
        }
        return insertLine;
    }

    public static InsertResult insert(Document expected, int beforeLine, String code) throws IOException {
        Objects.requireNonNull(expected);
        if (code == null || code.isBlank()) throw new IllegalArgumentException(PlayerText.tr("当前没有可以插入的暂存代码。"));
        Document current = read(expected.path());
        requireUnchanged(expected, current);
        if (beforeLine < 1 || beforeLine > current.lines().size() + 1) {
            throw new IllegalArgumentException(PlayerText.tr("插入行号应在 1 到 %s 之间。", (current.lines().size() + 1)));
        }

        String original = current.text();
        String newline = newlineOf(original);
        String normalized = code.replace("\r\n", "\n").replace('\r', '\n');
        if (normalized.startsWith("\uFEFF")) normalized = normalized.substring(1);
        while (normalized.endsWith("\n")) normalized = normalized.substring(0, normalized.length() - 1);
        if (normalized.isBlank()) throw new IllegalArgumentException(PlayerText.tr("当前没有可以插入的暂存代码。"));
        List<String> codeLines = List.of(normalized.split("\n", -1));
        String indent = indentationAt(current, beforeLine);
        String inserted = String.join(newline, codeLines.stream()
                .map(line -> line.isEmpty() ? "" : indent + line).toList());
        int offset = offsetOfLine(original, beforeLine, current.lines().size());
        String prefix = original.substring(0, offset);
        String suffix = original.substring(offset);
        boolean prefixHasContent = !withoutBom(prefix).isEmpty();
        String updated = prefix + (prefixHasContent && !endsWithNewline(prefix) ? newline : "")
                + inserted + (!suffix.isEmpty() || withoutBom(original).isEmpty() || endsWithNewline(original)
                ? newline : "") + suffix;

        Path path = current.path();
        Path backup = commit(current, updated);
        return new InsertResult(new Document(path, updated, logicalLines(updated), true),
                codeLines.size(), beforeLine + codeLines.size(), backup);
    }

    public static EditResult replaceLines(Document expected, int startLine, int endLine, String replacement)
            throws IOException {
        Objects.requireNonNull(expected);
        Document current = read(expected.path());
        requireUnchanged(expected, current);
        validateRange(current, startLine, endLine);
        String original = current.text();
        String newline = newlineOf(original);
        String normalized = replacement == null ? "" : replacement.replace("\r\n", "\n").replace('\r', '\n');
        if (normalized.startsWith("\uFEFF")) normalized = normalized.substring(1);
        while (normalized.endsWith("\n")) normalized = normalized.substring(0, normalized.length() - 1);
        if (normalized.isBlank()) throw new IllegalArgumentException(PlayerText.tr("代码块不能为空；如需删除，请使用删除按钮。"));
        int startOffset = offsetOfLine(original, startLine, current.lines().size());
        int endOffset = offsetOfLine(original, endLine + 1, current.lines().size());
        String prefix = original.substring(0, startOffset);
        String suffix = original.substring(endOffset);
        String updated = prefix + normalized + (suffix.isEmpty()
                ? endsWithNewline(original) ? newline : "" : newline) + suffix;
        Path backup = commit(current, updated);
        return new EditResult(new Document(current.path(), updated, logicalLines(updated), true), backup);
    }

    public static EditResult deleteLines(Document expected, int startLine, int endLine) throws IOException {
        return deleteRanges(expected, List.of(new int[]{startLine, endLine}));
    }

    public static EditResult deleteRanges(Document expected, Collection<int[]> ranges) throws IOException {
        Objects.requireNonNull(expected);
        Document current = read(expected.path());
        requireUnchanged(expected, current);
        List<int[]> ordered = new java.util.ArrayList<>(ranges);
        for (int[] range : ordered) {
            if (range == null || range.length != 2) throw new IllegalArgumentException(PlayerText.tr("行范围无效。"));
            validateRange(current, range[0], range[1]);
        }
        ordered.sort(Comparator.comparingInt((int[] range) -> range[0]).reversed());
        for (int index = 1; index < ordered.size(); index++) {
            if (ordered.get(index - 1)[0] <= ordered.get(index)[1]) {
                throw new IllegalArgumentException(PlayerText.tr("配方代码块范围重叠，未修改脚本。"));
            }
        }
        String original = current.text();
        StringBuilder updated = new StringBuilder(original);
        for (int[] range : ordered) {
            int startOffset = offsetOfLine(original, range[0], current.lines().size());
            int endOffset = offsetOfLine(original, range[1] + 1, current.lines().size());
            updated.delete(startOffset, endOffset);
        }
        String text = removeEmptyRecipeEventWrappers(updated.toString());
        Path backup = commit(current, text);
        return new EditResult(new Document(current.path(), text, logicalLines(text), true), backup);
    }

    private static String removeEmptyRecipeEventWrappers(String source) {
        Pattern wrapperStart = Pattern.compile("(?m)^[\\t ]*ServerEvents\\s*\\.\\s*recipes\\s*\\(");
        Matcher matcher = wrapperStart.matcher(source);
        List<int[]> removals = new java.util.ArrayList<>();
        while (matcher.find()) {
            int openBrace = findArrowBodyOpen(source, matcher.start());
            if (openBrace < 0) continue;
            int closeBrace = findMatchingBrace(source, openBrace);
            if (closeBrace < 0 || !source.substring(openBrace + 1, closeBrace).isBlank()) continue;
            int closeCall = closeBrace + 1;
            while (closeCall < source.length() && Character.isWhitespace(source.charAt(closeCall))) closeCall++;
            if (closeCall >= source.length() || source.charAt(closeCall) != ')') continue;
            closeCall++;
            while (closeCall < source.length() && Character.isWhitespace(source.charAt(closeCall))
                    && source.charAt(closeCall) != '\n' && source.charAt(closeCall) != '\r') closeCall++;
            if (closeCall < source.length() && source.charAt(closeCall) == ';') closeCall++;

            int lineStart = source.lastIndexOf('\n', matcher.start());
            lineStart = lineStart < 0 ? 0 : lineStart + 1;
            int lineEnd = closeCall;
            while (lineEnd < source.length() && source.charAt(lineEnd) != '\n' && source.charAt(lineEnd) != '\r') {
                if (!Character.isWhitespace(source.charAt(lineEnd))) break;
                lineEnd++;
            }
            if (lineEnd < source.length() && (source.charAt(lineEnd) == '\n' || source.charAt(lineEnd) == '\r')) {
                if (source.charAt(lineEnd++) == '\r' && lineEnd < source.length() && source.charAt(lineEnd) == '\n') lineEnd++;
            }
            removals.add(new int[]{lineStart, lineEnd});
            matcher.region(Math.max(matcher.end(), lineEnd), source.length());
        }
        if (removals.isEmpty()) return source;
        StringBuilder cleaned = new StringBuilder(source);
        removals.sort(Comparator.comparingInt((int[] range) -> range[0]).reversed());
        for (int[] range : removals) cleaned.delete(range[0], range[1]);
        return cleaned.toString();
    }

    private static int findArrowBodyOpen(String source, int from) {
        char quote = 0;
        boolean escaped = false;
        boolean lineComment = false;
        boolean blockComment = false;
        boolean arrowSeen = false;
        for (int index = from; index < source.length(); index++) {
            char ch = source.charAt(index);
            char next = index + 1 < source.length() ? source.charAt(index + 1) : 0;
            if (lineComment) {
                if (ch == '\n' || ch == '\r') lineComment = false;
                continue;
            }
            if (blockComment) {
                if (ch == '*' && next == '/') {
                    blockComment = false;
                    index++;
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
                index++;
                continue;
            }
            if (ch == '/' && next == '*') {
                blockComment = true;
                index++;
                continue;
            }
            if (ch == '\'' || ch == '"' || ch == '`') {
                quote = ch;
                continue;
            }
            if (ch == '=' && next == '>') {
                arrowSeen = true;
                index++;
                continue;
            }
            if (arrowSeen && ch == '{') return index;
            if (arrowSeen && (ch == ';' || ch == ')')) return -1;
        }
        return -1;
    }

    private static int findMatchingBrace(String source, int openBrace) {
        int depth = 0;
        char quote = 0;
        boolean escaped = false;
        boolean lineComment = false;
        boolean blockComment = false;
        for (int index = openBrace; index < source.length(); index++) {
            char ch = source.charAt(index);
            char next = index + 1 < source.length() ? source.charAt(index + 1) : 0;
            if (lineComment) {
                if (ch == '\n' || ch == '\r') lineComment = false;
                continue;
            }
            if (blockComment) {
                if (ch == '*' && next == '/') {
                    blockComment = false;
                    index++;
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
                index++;
                continue;
            }
            if (ch == '/' && next == '*') {
                blockComment = true;
                index++;
                continue;
            }
            if (ch == '\'' || ch == '"' || ch == '`') {
                quote = ch;
                continue;
            }
            if (ch == '{') depth++;
            else if (ch == '}' && --depth == 0) return index;
        }
        return -1;
    }

    private static void validateRange(Document document, int startLine, int endLine) {
        if (!document.exists()) throw new IllegalArgumentException(PlayerText.tr("脚本文件不存在。"));
        if (startLine < 1 || endLine < startLine || endLine > document.lines().size()) {
            throw new IllegalArgumentException(PlayerText.tr("配方代码块的行范围无效，请重新读取文件。"));
        }
    }

    private static Path commit(Document expected, String updated) throws IOException {
        Path path = expected.path();
        Path parent = path.getParent();
        Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, ".kubejs-hand-copy-", ".tmp");
        Path backup = expected.exists() ? path.resolveSibling(path.getFileName() + ".bak") : null;
        try {
            Files.writeString(temporary, updated, StandardCharsets.UTF_8,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            requireUnchanged(expected, read(path));
            if (expected.exists()) {
                if (Files.exists(backup, LinkOption.NOFOLLOW_LINKS)) {
                    if (!Files.isRegularFile(backup, LinkOption.NOFOLLOW_LINKS)) {
                        throw new IOException("唯一备份路径已存在，但它不是普通文件：" + backup.getFileName());
                    }
                } else {
                    List<Path> legacyBackups = legacyBackups(path);
                    Path previousBackup = oldest(legacyBackups);
                    if (previousBackup == null) {
                        Files.writeString(backup, expected.text(), StandardCharsets.UTF_8,
                                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                    } else {
                        Files.copy(previousBackup, backup, StandardCopyOption.COPY_ATTRIBUTES);
                    }
                }
                removeLegacyBackups(path, backup);
            }
            requireUnchanged(expected, read(path));
            if (expected.exists()) {
                try {
                    Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } else {
                Files.move(temporary, path);
            }
            return backup;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static List<Path> legacyBackups(Path path) throws IOException {
        Path parent = path.getParent();
        String fileName = path.getFileName().toString();
        Pattern pattern = Pattern.compile(Pattern.quote(fileName) + "\\.[0-9]+\\.bak");
        try (Stream<Path> entries = Files.list(parent)) {
            return entries.filter(candidate -> pattern.matcher(candidate.getFileName().toString()).matches())
                    .filter(candidate -> Files.isRegularFile(candidate, LinkOption.NOFOLLOW_LINKS))
                    .toList();
        }
    }

    private static Path oldest(List<Path> backups) throws IOException {
        Path oldest = null;
        long oldestModified = Long.MAX_VALUE;
        for (Path backup : backups) {
            long modified = Files.getLastModifiedTime(backup, LinkOption.NOFOLLOW_LINKS).toMillis();
            if (modified < oldestModified) {
                oldest = backup;
                oldestModified = modified;
            }
        }
        return oldest;
    }

    private static void removeLegacyBackups(Path path, Path canonicalBackup) throws IOException {
        for (Path legacy : legacyBackups(path)) {
            if (!legacy.equals(canonicalBackup)) Files.deleteIfExists(legacy);
        }
    }

    private static void requireUnchanged(Document expected, Document current) throws IOException {
        if (expected.exists() != current.exists() || !expected.text().equals(current.text())) {
            throw new IOException("目标文件已在外部修改，请重新读取文件并确认插入位置。");
        }
    }

    private static List<String> logicalLines(String text) {
        return withoutBom(text).lines().toList();
    }

    private static String withoutBom(String text) {
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    private static String newlineOf(String text) {
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character == '\n') return "\n";
            if (character == '\r') return index + 1 < text.length() && text.charAt(index + 1) == '\n' ? "\r\n" : "\r";
        }
        return "\n";
    }

    private static boolean endsWithNewline(String text) {
        return text.endsWith("\n") || text.endsWith("\r");
    }

    private static int offsetOfLine(String text, int beforeLine, int lineCount) {
        if (beforeLine == lineCount + 1) return text.length();
        int offset = text.startsWith("\uFEFF") ? 1 : 0;
        int line = 1;
        while (line < beforeLine && offset < text.length()) {
            char character = text.charAt(offset++);
            if (character == '\r') {
                if (offset < text.length() && text.charAt(offset) == '\n') offset++;
                line++;
            } else if (character == '\n') {
                line++;
            }
        }
        return offset;
    }

    private static String indentationAt(Document document, int beforeLine) {
        List<String> lines = document.lines();
        if (lines.isEmpty()) return "";
        String line = lines.get(Math.min(beforeLine - 1, lines.size() - 1));
        int end = 0;
        while (end < line.length() && (line.charAt(end) == ' ' || line.charAt(end) == '\t')) end++;
        return line.substring(0, end);
    }
}
