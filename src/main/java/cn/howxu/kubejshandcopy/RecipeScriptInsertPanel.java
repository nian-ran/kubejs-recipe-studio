package cn.howxu.kubejshandcopy;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Collection;

/** File selection and insertion controls displayed inside the recipe editor. */
public final class RecipeScriptInsertPanel {
    /** Right inset of the insert-page footer buttons. */
    static final int INSERT_FOOTER_RIGHT_MARGIN = 14;
    static final int INSERT_FOOTER_GAP = 8;
    /** Wide enough for "Reload scripts and recipes" plus the 6px button-text inset. */
    static final int INSERT_FOOTER_RELOAD_WIDTH = 150;
    /** Wide enough for "Insert at the selected position" plus the 6px button-text inset. */
    static final int INSERT_FOOTER_ACTION_WIDTH = 170;
    static final int MANAGE_DELETE_X = 136;
    /** Wide enough for "Delete block" plus the 6px button-text inset. */
    static final int MANAGE_DELETE_WIDTH = 74;
    static final int MANAGE_JEI_DELETE_X = 214;
    static final int MANAGE_JEI_DELETE_WIDTH = 84;
    static final int MANAGE_STAGE_X = 302;
    static final int MANAGE_STAGE_WIDTH = 96;

    private static boolean ldlibDecorations;
    private static RecipeScriptInsertPanel painting;
    private record PreviewLine(int sourceLine, int sourceColumnStart, String text, boolean firstPart, boolean endOfFile) {
    }

    private record FindMatch(int sourceLine, int startColumn, int endColumn) {
    }

    public record JeiDeleteResult(int deletedBlocks, List<ResourceLocation> unmatchedIds, int alreadyRemovedIds) {
        public JeiDeleteResult {
            unmatchedIds = List.copyOf(unmatchedIds);
        }
    }

    private static final int TEXT = LdlibUiStyle.TEXT;
    private static final int SECONDARY = LdlibUiStyle.SECONDARY;
    private static final int ACCENT = LdlibUiStyle.ACCENT;
    private static final int LINE_HEIGHT = 14;
    private static final int FILE_ROW_HEIGHT = 20;
    private static final int SCROLLER_HEIGHT = 15;
    private static final int SCROLLER_HIT_WIDTH = 13;
    private static final String DEFAULT_PATH = "kubejs_hand_copy_recipes.js";

    private boolean open;
    private boolean settingsLoaded;
    private String pathText = DEFAULT_PATH;
    private String lineText = "1";
    private String savedPath;
    private int savedLine;
    private EditBox pathBox;
    private EditBox lineBox;
    private EditBox searchBox;
    private EditBox findBox;
    private boolean findOpen;
    private String findText = "";
    private List<FindMatch> findMatches = List.of();
    private Map<Integer, List<FindMatch>> findMatchesByLine = Map.of();
    private int findMatchIndex;
    private boolean choosingFile;
    private boolean managingBlocks;
    private boolean editingBlock;
    private List<Path> scriptFiles = List.of();
    private List<Path> visibleFiles = List.of();
    private String searchText = "";
    private int fileScroll;
    private int selectedFile;
    private boolean scrollerDragging;
    private int scrollerDragOffset;
    private String fileListMessage = "";
    private RecipeScriptFiles.Document document;
    private List<RecipeScriptBlocks.Block> recipeBlocks = List.of();
    private int selectedBlock;
    private MultiLineEditBox blockEditor;
    private Font blockEditorFont;
    private String blockEditorText = "";
    private int scroll;
    private int left;
    private int top;
    private int width;
    private int height;
    private String message =PlayerText.tr("读取文件后，点击一行指定插入位置。");
    private List<PreviewLine> wrappedPreview = List.of();
    private RecipeScriptFiles.Document wrappedDocument;
    private Font wrappedFont;
    private int wrappedWidth = -1;
    private List<String> footerPositionLines = List.of();
    private List<String> footerHintLines = List.of();
    private List<String> footerStatusLines = List.of();
    /** Distance from the panel bottom to the preview bottom. Grows when footer text wraps. */
    private int previewBottomInset = 87;
    private int positionFirstOffset = 84;
    private int hintFirstOffset = 74;
    private int statusFirstOffset = 60;

    public boolean isOpen() {
        return open;
    }

    public void open() {
        loadSettings();
        ensureWidgets(Minecraft.getInstance().font);
        open = true;
        findOpen = false;
        choosingFile = false;
        managingBlocks = false;
        editingBlock = false;
        scrollerDragging = false;
        clearFocus();
        readDocument();
    }

    public void close() {
        open = false;
        findOpen = false;
        choosingFile = false;
        scrollerDragging = false;
        clearFocus();
        saveSettings();
    }

    public void clearFocus() {
        if (pathBox != null) pathBox.setFocused(false);
        if (lineBox != null) lineBox.setFocused(false);
        if (searchBox != null) searchBox.setFocused(false);
        if (findBox != null) findBox.setFocused(false);
        if (blockEditor != null) blockEditor.setFocused(false);
    }

    public boolean hasTextFocus() {
        return pathBox != null && pathBox.isFocused() || lineBox != null && lineBox.isFocused()
                || searchBox != null && searchBox.isFocused()
                || findBox != null && findBox.isFocused()
                || blockEditor != null && blockEditor.isFocused();
    }

    public boolean handleEscape() {
        if (findOpen) {
            findOpen = false;
            clearFocus();
            return true;
        }
        if (editingBlock) {
            editingBlock = false;
            blockEditor = null;
            blockEditorText = "";
            clearFocus();
            message =PlayerText.tr("已取消代码块编辑；脚本文件未修改。");
            return true;
        }
        if (!choosingFile) return false;
        choosingFile = false;
        clearFocus();
        return true;
    }

    public Path targetPath() {
        loadSettings();
        return RecipeScriptFiles.resolve(Minecraft.getInstance().gameDirectory.toPath(), pathText);
    }

    public void render(GuiGraphics graphics, Font font, int left, int top, int width, int height,
                       int mouseX, int mouseY, int recipeCount, boolean includeWrapper) {
        this.left = left;
        this.top = top;
        this.width = width;
        this.height = height;
        ensureWidgets(font);

        graphics.drawString(font, tr("insert.target"),
                left + 14, top + 49, TEXT, false);
        drawField(graphics, pathBox, left + 14, top + 65, width - 190, 22, mouseX, mouseY);
        drawButton(graphics, font, left + width - 166, top + 65, 78, 22,
                tr("insert.choose_file"), mouseX, mouseY, true);
        drawButton(graphics, font, left + width - 80, top + 65, 66, 22,
                tr("insert.read_file"), mouseX, mouseY, true);

        if (choosingFile) {
            graphics.drawString(font, tr("insert.search"), left + 14, top + 106, TEXT, false);
            drawField(graphics, searchBox, left + 48, top + 99, width - 62, 22, mouseX, mouseY);
        } else if (managingBlocks) {
            String selected = recipeBlocks.isEmpty() ? PlayerText.tr("未识别到配方代码块")
                    : PlayerText.tr("代码块 ") + (selectedBlock + 1) + " / " + recipeBlocks.size() + " · "
                    + recipeBlocks.get(selectedBlock).title();
            // The Back to insert button starts at width - 126. width - 150 leaves a 10px gap
            // after the 14px left inset, and does not shrink the title to 40px at the default width.
            graphics.drawString(font, clipped(font, selected, selectedBlockRowWidth(width)), left + 14, top + 106, ACCENT, false);
            drawButton(graphics, font, left + width - 126, top + 99, 112, 22,
                    tr("insert.back"), mouseX, mouseY, true);
            int rowY = top + 123;
            drawButton(graphics, font, left + 14, rowY, 24, 20, "‹", mouseX, mouseY,
                    !recipeBlocks.isEmpty());
            drawButton(graphics, font, left + 42, rowY, 24, 20, "›", mouseX, mouseY,
                    !recipeBlocks.isEmpty());
            drawButton(graphics, font, left + 70, rowY, 62, 20,
                    editingBlock ? tr("insert.cancel_edit") : tr("insert.edit_block"), mouseX, mouseY,
                    !recipeBlocks.isEmpty());
            drawButton(graphics, font, left + MANAGE_DELETE_X, rowY, MANAGE_DELETE_WIDTH, 20,
                    tr("insert.delete_block"), mouseX, mouseY, !editingBlock && !recipeBlocks.isEmpty());
            drawButton(graphics, font, left + MANAGE_JEI_DELETE_X, rowY, MANAGE_JEI_DELETE_WIDTH, 20,
                    tr("insert.jei_delete"), mouseX, mouseY, !editingBlock && document != null);
            drawButton(graphics, font, left + MANAGE_STAGE_X, rowY, MANAGE_STAGE_WIDTH, 20,
                    tr("insert.stage_block"), mouseX, mouseY, !editingBlock && !recipeBlocks.isEmpty());
        } else {
            graphics.drawString(font, tr("insert.line_prefix"), left + 14, top + 106, TEXT, false);
            drawField(graphics, lineBox, left + 32, top + 99, 64, 22, mouseX, mouseY);
            graphics.drawString(font, tr("insert.before_line"), left + 104, top + 106, TEXT, false);
            drawButton(graphics, font, left + width - 166, top + 99, 78, 22,
                    tr("insert.manage"), mouseX, mouseY, document != null && !recipeBlocks.isEmpty());
            drawButton(graphics, font, left + width - 80, top + 99, 66, 22,
                    tr("insert.end"), mouseX, mouseY, document != null);
        }

        String summary = choosingFile ? PlayerText.tr("选择插入文件 · ") + PlayerText.tr("%s / %s 个脚本", visibleFiles.size(), scriptFiles.size())
                : managingBlocks ? PlayerText.tr("脚本中识别到 ") + PlayerText.tr("%s 个配方代码块", recipeBlocks.size())
                : tr("insert.summary", recipeCount, includeWrapper ? tr("insert.wrapper_on") : tr("insert.wrapper_off"));
        if (findOpen && !choosingFile && !managingBlocks) {
            int findY = top + 124;
            drawField(graphics, findBox, left + 14, findY, width - 170, 22, mouseX, mouseY);
            drawButton(graphics, font, left + width - 152, findY, 24, 22,
                    "‹", mouseX, mouseY, !findMatches.isEmpty());
            String count = findMatches.isEmpty() ? "0/0"
                    : (findMatchIndex + 1) + "/" + findMatches.size();
            graphics.drawString(font, count, left + width - 122, findY + 7, ACCENT, false);
            drawButton(graphics, font, left + width - 76, findY, 24, 22,
                    "›", mouseX, mouseY, !findMatches.isEmpty());
            drawButton(graphics, font, left + width - 48, findY, 34, 22,
                    "×", mouseX, mouseY, true);
        } else if (!managingBlocks) {
            graphics.drawString(font, clipped(font, summary, width - 28), left + 14, top + 130, ACCENT, false);
        }
        if (managingBlocks) {
            String manageHint = editingBlock ? PlayerText.tr("编辑后保存到左侧暂存区；原脚本文件保持不变。")
                    : PlayerText.tr("选择代码块后可编辑、删除，或加入暂存区作为独立模块。");
            List<String> manageHintLines = WorkshopWidgets.wrapped(font, manageHint, Math.max(1, width - 28));
            // One line stays at top + 151. Two English lines start a little higher so the
            // second line ends before the preview, which starts at top + 170.
            int manageHintY = manageHintLines.size() > 1 ? top + 146 : top + 151;
            for (String line : manageHintLines) {
                graphics.drawString(font, line, left + 14, manageHintY, SECONDARY, false);
                manageHintY += 10;
            }
        } else if (!findOpen) {
            graphics.drawString(font, choosingFile ? PlayerText.tr("点击文件载入预览；支持子文件夹和搜索。")
                : tr("insert.click_line"), left + 14, top + 144, SECONDARY, false);
        }
        layoutInsertFooter(font, includeWrapper);
        if (choosingFile) drawFilePicker(graphics, font, mouseX, mouseY);
        else if (managingBlocks && editingBlock) drawBlockEditor(graphics, font, mouseX, mouseY);
        else drawFilePreview(graphics, font);

        // Footer text sits above the action buttons. Extra wrapped lines move up
        // into the preview instead of being cut with an ellipsis.
        drawFooterLines(graphics, font, footerPositionLines, positionFirstOffset, SECONDARY);
        drawFooterLines(graphics, font, footerHintLines, hintFirstOffset, SECONDARY);
        drawFooterLines(graphics, font, footerStatusLines, statusFirstOffset, ACCENT);
        graphics.drawString(font, choosingFile ? PlayerText.tr("Esc 返回预览") : managingBlocks
                ? editingBlock ? PlayerText.tr("Ctrl + Enter 放入左侧暂存区") : PlayerText.tr("点击预览行选择代码块")
                : findOpen ? PlayerText.tr("Ctrl + F 关闭 · Enter 下一个 · Shift + Enter 上一个")
                : PlayerText.tr("Ctrl + F 查找 · Ctrl + Enter 插入"), left + 14, top + height - 44, SECONDARY, false);
        if (!choosingFile) {
            drawButton(graphics, font, insertFooterReloadX(left, width), top + height - 32, INSERT_FOOTER_RELOAD_WIDTH, 23,
                    PlayerText.tr("重载脚本与配方"), mouseX, mouseY, !editingBlock);
        }
        drawButton(graphics, font, insertFooterActionX(left, width), top + height - 32, INSERT_FOOTER_ACTION_WIDTH, 23,
                choosingFile ? PlayerText.tr("刷新文件列表") : managingBlocks
                        ? editingBlock ? PlayerText.tr("保存到暂存区") : PlayerText.tr("重新读取脚本")
                        : PlayerText.tr("插入到所选位置"), mouseX, mouseY,
                choosingFile || managingBlocks ? editingBlock || document != null
                        : document != null && recipeCount > 0);
    }

    void paintDecorations(GuiGraphics graphics, Font font, int left, int top, int width, int height,
                          int mouseX, int mouseY, int recipeCount, boolean includeWrapper) {
        ldlibDecorations = true;
        painting = this;
        try {
            render(graphics, font, left, top, width, height, mouseX, mouseY, recipeCount, includeWrapper);
        } finally {
            ldlibDecorations = false;
            painting = null;
        }
    }

    private void ensureWidgets(Font font) {
        if (pathBox != null) return;
        pathBox = new EditBox(font, 0, 0, 100, 18, Component.literal(PlayerText.tr("目标脚本路径")));
        pathBox.setMaxLength(2048);
        pathBox.setBordered(false);
        pathBox.setTextColor(LdlibUiStyle.TEXT_FIELD_TEXT);
        pathBox.setTextShadow(false);
        pathBox.setValue(pathText);
        pathBox.setResponder(value -> {
            if (!value.equals(pathText)) {
                pathText = value;
                document = null;
                scroll = 0;
                refreshFindMatches(false);
                message =PlayerText.tr("路径已修改，请先读取目标文件。");
            }
        });
        lineBox = new EditBox(font, 0, 0, 60, 18, Component.literal(PlayerText.tr("插入行号")));
        lineBox.setMaxLength(9);
        lineBox.setBordered(false);
        lineBox.setTextColor(LdlibUiStyle.TEXT_FIELD_TEXT);
        lineBox.setTextShadow(false);
        lineBox.setFilter(value -> value.isEmpty() || value.chars().allMatch(Character::isDigit));
        lineBox.setValue(lineText);
        lineBox.setResponder(value -> lineText = value);
        searchBox = new EditBox(font, 0, 0, 100, 18, Component.literal(PlayerText.tr("搜索脚本文件")));
        searchBox.setMaxLength(256);
        searchBox.setBordered(false);
        searchBox.setTextColor(LdlibUiStyle.TEXT_FIELD_TEXT);
        searchBox.setTextShadow(false);
        searchBox.setResponder(value -> {
            searchText = value;
            filterFiles();
        });
        findBox = new EditBox(font, 0, 0, 100, 18, Component.literal(PlayerText.tr("查找脚本内容")));
        findBox.setMaxLength(512);
        findBox.setBordered(false);
        findBox.setTextColor(LdlibUiStyle.TEXT_FIELD_TEXT);
        findBox.setTextShadow(false);
        findBox.setValue(findText);
        findBox.setResponder(value -> {
            findText = value;
            refreshFindMatches(true);
        });
    }

    private void openFilePicker() {
        choosingFile = true;
        scrollerDragging = false;
        clearFocus();
        searchBox.setValue("");
        searchText = "";
        loadFileList();
        searchBox.setFocused(true);
    }

    private void loadFileList() {
        try {
            scriptFiles = RecipeScriptFiles.listScripts(Minecraft.getInstance().gameDirectory.toPath());
            filterFiles();
            try {
                int current = visibleFiles.indexOf(targetPath());
                if (current >= 0) selectFileRow(current);
            } catch (RuntimeException ignored) {
                // An incomplete typed path does not prevent choosing an existing file.
            }
        } catch (IOException | RuntimeException exception) {
            scriptFiles = visibleFiles = List.of();
            fileScroll = selectedFile = 0;
            fileListMessage =PlayerText.tr("读取脚本列表失败：%s", detail(exception));
        }
    }

    private void filterFiles() {
        String query = searchText.strip().toLowerCase(Locale.ROOT);
        visibleFiles = scriptFiles.stream()
                .filter(path -> fileName(path).toLowerCase(Locale.ROOT).contains(query)).toList();
        fileScroll = selectedFile = 0;
        fileListMessage =scriptFiles.isEmpty() ? PlayerText.tr("未找到 .js 脚本，可在上方手动填写新路径。") : visibleFiles.isEmpty() ? PlayerText.tr("没有匹配项，请修改搜索条件。") : PlayerText.tr("↑↓ 选择、Enter 载入；列表中仅包含 .js 文件。");
    }

    private String fileName(Path path) {
        Path scripts = Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize()
                .resolve("kubejs").resolve("server_scripts");
        return scripts.relativize(path).toString().replace('\\', '/');
    }

    private int visibleFileRows() {
        return Math.max(1, (previewBottom() - previewTop() - 8) / FILE_ROW_HEIGHT);
    }

    private void selectFileRow(int index) {
        if (visibleFiles.isEmpty()) return;
        selectedFile = Math.clamp(index, 0, visibleFiles.size() - 1);
        if (selectedFile < fileScroll) fileScroll = selectedFile;
        if (selectedFile >= fileScroll + visibleFileRows()) fileScroll = selectedFile - visibleFileRows() + 1;
    }

    private void chooseFile(int index) {
        if (index < 0 || index >= visibleFiles.size()) return;
        String selected = visibleFiles.get(index).toString();
        pathBox.setValue(selected);
        clearFocus();
        readDocument();
    }

    private void drawFilePicker(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        int y = previewTop();
        int bottom = previewBottom();
        LdlibUiStyle.drawPanelBackground(graphics, left + 13, y, width - 26, bottom - y);
        fileScroll = Math.clamp(fileScroll, 0, Math.max(0, visibleFiles.size() - visibleFileRows()));
        if (visibleFiles.isEmpty()) {
            graphics.drawString(font, scriptFiles.isEmpty() ? PlayerText.tr("此目录中没有可选脚本。") : PlayerText.tr("没有匹配的脚本文件。"),
                    left + 22, y + 10, SECONDARY, false);
            drawPreviewScroller(graphics, 0, 0);
            return;
        }
        for (int row = 0; row < visibleFileRows() && fileScroll + row < visibleFiles.size(); row++) {
            int index = fileScroll + row;
            int rowY = y + 4 + row * FILE_ROW_HEIGHT;
            boolean hovered = inside(mouseX, mouseY, left + 15, rowY, width - 42, FILE_ROW_HEIGHT);
            LdlibUiStyle.drawButtonBackground(graphics, left + 15, rowY, width - 42,
                    FILE_ROW_HEIGHT - 1, hovered || selectedFile == index);
            graphics.drawString(font, clipped(font, fileName(visibleFiles.get(index)), width - 60),
                    left + 23, rowY + 6, TEXT, false);
        }
        drawPreviewScroller(graphics, visibleFiles.size() - visibleFileRows(), fileScroll);
    }

    private void drawFilePreview(GuiGraphics graphics, Font font) {
        int y = previewTop();
        int bottom = previewBottom();
        LdlibUiStyle.drawPanelBackground(graphics, left + 13, y, width - 26, bottom - y);
        if (document == null) {
            graphics.drawString(font, PlayerText.tr("请先读取目标脚本。"), left + 22, y + 8, SECONDARY, false);
            drawPreviewScroller(graphics, 0, 0);
            return;
        }
        List<PreviewLine> lines = wrappedPreview(font);
        int total = lines.size();
        scroll = Math.clamp(scroll, 0, Math.max(0, total - visibleRows()));
        int selected = parsedLine();
        int gutter = previewGutter(font);
        for (int row = 0; row < visibleRows() && scroll + row < total; row++) {
            int index = scroll + row;
            PreviewLine previewLine = lines.get(index);
            int line = previewLine.sourceLine();
            int lineY = y + 4 + row * LINE_HEIGHT;
            boolean active = managingBlocks ? selectedLineInBlock(line) : selected == line;
            if (active) {
                graphics.fill(left + 15, lineY - 1, left + width - 27, lineY + LINE_HEIGHT - 1,
                        0x669CD3FF);
                graphics.fill(left + 15, lineY - 1, left + 17, lineY + LINE_HEIGHT - 1, ACCENT);
            }
            String number = previewLine.firstPart()
                    ? (active ? "→" : " ") + line : "↳";
            int textX = left + 20 + gutter;
            if (findOpen) {
                List<FindMatch> lineMatches = findMatchesByLine.getOrDefault(line, List.of());
                FindMatch current = findMatches.isEmpty() ? null : findMatches.get(findMatchIndex);
                int segmentStart = previewLine.sourceColumnStart();
                int segmentEnd = segmentStart + previewLine.text().length();
                for (FindMatch match : lineMatches) {
                    int start = Math.max(match.startColumn(), segmentStart);
                    int end = Math.min(match.endColumn(), segmentEnd);
                    if (start >= end) continue;
                    int startX = textX + font.width(previewLine.text().substring(0, start - segmentStart));
                    int endX = textX + font.width(previewLine.text().substring(0, end - segmentStart));
                    graphics.fill(startX, lineY - 1, Math.max(startX + 2, endX), lineY + LINE_HEIGHT - 1,
                            match.equals(current) ? 0x99FFD66B : 0x55FFD66B);
                }
            }
            graphics.drawString(font, number, left + 19, lineY,
                    active ? ACCENT : SECONDARY, false);
            graphics.drawString(font, previewLine.text(), textX, lineY,
                    previewLine.endOfFile() ? ACCENT : TEXT, false);
        }
        drawPreviewScroller(graphics, total - visibleRows(), scroll);
    }

    private List<PreviewLine> wrappedPreview(Font font) {
        if (document == null) return List.of();
        if (wrappedDocument == document && wrappedFont == font && wrappedWidth == width) return wrappedPreview;

        int gutter = previewGutter(font);
        int maxWidth = Math.max(8, width - gutter - 52);
        List<PreviewLine> lines = new ArrayList<>();
        for (int sourceIndex = 0; sourceIndex < document.lines().size(); sourceIndex++) {
            String remaining = document.lines().get(sourceIndex).replace("\t", "    ");
            if (remaining.isEmpty()) {
                lines.add(new PreviewLine(sourceIndex + 1, 0, "", true, false));
                continue;
            }
            boolean firstPart = true;
            int sourceColumn = 0;
            while (!remaining.isEmpty()) {
                String part = font.plainSubstrByWidth(remaining, maxWidth);
                if (part.isEmpty()) part = remaining.substring(0, remaining.offsetByCodePoints(0, 1));
                int consumed = preferredWrapIndex(remaining, part.length());
                String rawPart = remaining.substring(0, consumed);
                String visiblePart = rawPart.stripTrailing();
                if (visiblePart.isEmpty()) visiblePart = rawPart;
                lines.add(new PreviewLine(sourceIndex + 1, sourceColumn, visiblePart, firstPart, false));
                remaining = remaining.substring(consumed);
                int leadingWhitespace = remaining.length() - remaining.stripLeading().length();
                sourceColumn += consumed + leadingWhitespace;
                remaining = remaining.substring(leadingWhitespace);
                firstPart = false;
            }
        }

        int eofLine = document.lines().size() + 1;
        String eofText = document.exists() ? PlayerText.tr("〈文件末尾：在此追加〉") : PlayerText.tr("〈新文件：插入时创建〉");
        String remaining = eofText;
        boolean firstPart = true;
        while (!remaining.isEmpty()) {
            String part = font.plainSubstrByWidth(remaining, maxWidth);
            if (part.isEmpty()) part = remaining.substring(0, remaining.offsetByCodePoints(0, 1));
            int consumed = preferredWrapIndex(remaining, part.length());
            String visiblePart = remaining.substring(0, consumed).stripTrailing();
            if (visiblePart.isEmpty()) visiblePart = remaining.substring(0, consumed);
            lines.add(new PreviewLine(eofLine, 0, visiblePart, firstPart, true));
            remaining = remaining.substring(consumed).stripLeading();
            firstPart = false;
        }

        wrappedPreview = List.copyOf(lines);
        wrappedDocument = document;
        wrappedFont = font;
        wrappedWidth = width;
        return wrappedPreview;
    }

    private int previewGutter(Font font) {
        int total = document == null ? 1 : document.lines().size() + 1;
        return Math.max(34, font.width(Integer.toString(total)) + 18);
    }

    private String previewRange(List<PreviewLine> lines, int start, int count) {
        if (lines.isEmpty()) return "0–0";
        int first = -1;
        int last = -1;
        int end = Math.min(lines.size(), start + count);
        for (int index = Math.max(0, start); index < end; index++) {
            PreviewLine line = lines.get(index);
            if (line.endOfFile()) continue;
            if (first < 0) first = line.sourceLine();
            last = line.sourceLine();
        }
        return first < 0 ? PlayerText.tr("文件末尾插入位置") : PlayerText.tr("文件第 ") + PlayerText.tr("%s–%s 行", first, last);
    }

    private int preferredWrapIndex(String text, int maxCharacters) {
        if (maxCharacters >= text.length()) return text.length();
        int searchFrom = Math.max(1, maxCharacters * 2 / 3);
        for (int index = maxCharacters - 1; index >= searchFrom; index--) {
            char current = text.charAt(index);
            if (current == ' ' || current == ',') return index + 1;
        }
        for (int index = maxCharacters - 1; index >= searchFrom; index--) {
            char current = text.charAt(index);
            if (current == '_' || current == ':' || current == '.') return index + 1;
        }
        return maxCharacters;
    }

    private void drawBlockEditor(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (recipeBlocks.isEmpty()) {
            drawFilePreview(graphics, font);
            return;
        }
        RecipeScriptBlocks.Block block = recipeBlocks.get(selectedBlock);
        int x = left + 14;
        int y = previewTop();
        int boxWidth = width - 42;
        int boxHeight = previewBottom() - y;
        if (blockEditor == null || blockEditorFont != font || blockEditor.getWidth() != boxWidth
                || blockEditor.getHeight() != boxHeight) {
            boolean focused = blockEditor != null && blockEditor.isFocused();
            blockEditor = new MultiLineEditBox(font, x, y, boxWidth, boxHeight,
                    Component.literal(PlayerText.tr("配方代码块")), Component.literal(PlayerText.tr("编辑所选配方代码")));
            blockEditorFont = font;
            blockEditor.setValue(blockEditorText);
            blockEditor.setValueListener(value -> blockEditorText = value);
            blockEditor.setCharacterLimit(32767);
            blockEditor.setFocused(focused);
        }
        blockEditor.setX(x);
        blockEditor.setY(y);
        blockEditor.render(graphics, mouseX, mouseY, 0.0F);
    }

    private boolean selectedLineInBlock(int line) {
        if (recipeBlocks.isEmpty() || selectedBlock < 0 || selectedBlock >= recipeBlocks.size()) return false;
        RecipeScriptBlocks.Block block = recipeBlocks.get(selectedBlock);
        return line >= block.startLine() && line <= block.endLine();
    }

    public void mouseClicked(double mouseX, double mouseY, int button, List<String> recipes, boolean wrapper) {
        if (!open || button != 0) return;
        if (findOpen && !choosingFile && !managingBlocks) {
            int findY = top + 124;
            if (inside(mouseX, mouseY, left + 14, findY, width - 170, 22)) {
                clearFocus();
                findBox.mouseClicked(mouseX, mouseY, button);
                findBox.setFocused(true);
                return;
            }
            if (inside(mouseX, mouseY, left + width - 152, findY, 24, 22)) {
                clearFocus();
                findNext(-1);
                return;
            }
            if (inside(mouseX, mouseY, left + width - 76, findY, 24, 22)) {
                clearFocus();
                findNext(1);
                return;
            }
            if (inside(mouseX, mouseY, left + width - 48, findY, 34, 22)) {
                findOpen = false;
                clearFocus();
                return;
            }
        }
        if (inside(mouseX, mouseY, left + 14, top + 65, width - 190, 22)) {
            clearFocus();
            pathBox.mouseClicked(mouseX, mouseY, button);
            pathBox.setFocused(true);
            return;
        }
        if (choosingFile && inside(mouseX, mouseY, left + 48, top + 99, width - 62, 22)) {
            clearFocus();
            searchBox.mouseClicked(mouseX, mouseY, button);
            searchBox.setFocused(true);
            return;
        }
        if (!choosingFile && !managingBlocks && inside(mouseX, mouseY, left + 32, top + 99, 64, 22)) {
            clearFocus();
            lineBox.mouseClicked(mouseX, mouseY, button);
            lineBox.setFocused(true);
            return;
        }
        clearFocus();
        if (!choosingFile && inside(mouseX, mouseY, insertFooterReloadX(left, width), top + height - 32, INSERT_FOOTER_RELOAD_WIDTH, 23)) {
            reloadScriptsAndRecipes();
            return;
        }
        if (inside(mouseX, mouseY, left + width - 166, top + 65, 78, 22)) {
            openFilePicker();
            return;
        }
        if (choosingFile) {
            if (inside(mouseX, mouseY, left + width - 80, top + 65, 66, 22)) readDocument();
            else if (inside(mouseX, mouseY, insertFooterActionX(left, width), top + height - 32, INSERT_FOOTER_ACTION_WIDTH, 23)) loadFileList();
            else if (handlePreviewScrollerClick(mouseX, mouseY)) return;
            else if (inside(mouseX, mouseY, left + 14, previewTop() + 4,
                    width - 42, visibleFileRows() * FILE_ROW_HEIGHT)) {
                int row = (int) ((mouseY - previewTop() - 4) / FILE_ROW_HEIGHT);
                chooseFile(fileScroll + row);
            }
            return;
        }
        if (managingBlocks && inside(mouseX, mouseY, left + width - 126, top + 99, 112, 22)) {
            managingBlocks = false;
            editingBlock = false;
            blockEditor = null;
            clearFocus();
            return;
        }
        if (!managingBlocks && inside(mouseX, mouseY, left + width - 166, top + 99, 78, 22)) {
            if (document != null && !recipeBlocks.isEmpty()) {
                managingBlocks = true;
                selectedBlock = Math.clamp(selectedBlock, 0, recipeBlocks.size() - 1);
                clearFocus();
            }
            return;
        }
        if (managingBlocks) {
            if (editingBlock && inside(mouseX, mouseY, left + 70, top + 123, 62, 20)) {
                editingBlock = false;
                blockEditor = null;
                blockEditorText = "";
                clearFocus();
                message =PlayerText.tr("已取消代码块编辑；脚本文件未修改。");
                return;
            }
            if (!editingBlock && !recipeBlocks.isEmpty()) {
                int rowY = top + 123;
                if (inside(mouseX, mouseY, left + 14, rowY, 24, 20)) {
                    selectBlock(selectedBlock - 1);
                    return;
                }
                if (inside(mouseX, mouseY, left + 42, rowY, 24, 20)) {
                    selectBlock(selectedBlock + 1);
                    return;
                }
                if (inside(mouseX, mouseY, left + 70, rowY, 62, 20)) {
                    editingBlock = true;
                    blockEditorText = recipeBlocks.get(selectedBlock).code();
                    blockEditor = null;
                    return;
                }
                if (inside(mouseX, mouseY, left + MANAGE_DELETE_X, rowY, MANAGE_DELETE_WIDTH, 20)) {
                    deleteSelectedBlock();
                    return;
                }
                if (inside(mouseX, mouseY, left + MANAGE_JEI_DELETE_X, rowY, MANAGE_JEI_DELETE_WIDTH, 20)) {
                    RecipeCreatorOverlay.beginScriptBlockDeleteSelection();
                    message =PlayerText.tr("JEI 选择已启动；在物品上按 R 打开配方，再点击配方卡片。");
                    return;
                }
                if (inside(mouseX, mouseY, left + MANAGE_STAGE_X, rowY, MANAGE_STAGE_WIDTH, 20)) {
                    RecipeCreatorOverlay.importScriptBlock(recipeBlocks.get(selectedBlock));
                    message =PlayerText.tr("已将所选代码块加入暂存区；脚本原文保持不变。");
                    return;
                }
            }
            if (editingBlock && blockEditor != null
                    && inside(mouseX, mouseY, left + 14, previewTop(), width - 42, previewBottom() - previewTop())) {
                blockEditor.mouseClicked(mouseX, mouseY, button);
                blockEditor.setFocused(true);
                return;
            }
        }
        if (inside(mouseX, mouseY, left + width - 80, top + 65, 66, 22)) {
            readDocument();
        } else if (inside(mouseX, mouseY, left + width - 80, top + 99, 66, 22)) {
            if (managingBlocks) return;
            if (document != null) selectLine(document.lines().size() + 1);
            else message =PlayerText.tr("请先读取目标文件。");
        } else if (inside(mouseX, mouseY, insertFooterActionX(left, width), top + height - 32, INSERT_FOOTER_ACTION_WIDTH, 23)) {
            if (managingBlocks) {
                if (editingBlock) saveSelectedBlock();
                else readDocument();
            } else insert(recipes, wrapper);
        } else if (handlePreviewScrollerClick(mouseX, mouseY)) {
            return;
        } else if (document != null && inside(mouseX, mouseY, left + 14, previewTop() + 3,
                width - 42, visibleRows() * LINE_HEIGHT)) {
            int row = (int) ((mouseY - previewTop() - 4) / LINE_HEIGHT);
            List<PreviewLine> previewLines = wrappedPreview(Minecraft.getInstance().font);
            int visualIndex = scroll + row;
            if (row >= 0 && row < visibleRows() && visualIndex >= 0 && visualIndex < previewLines.size()) {
                int selected = previewLines.get(visualIndex).sourceLine();
                if (managingBlocks) selectBlockForLine(selected);
                else selectLine(selected);
            }
        }
    }

    public void mouseScrolled(double mouseX, double mouseY, double delta) {
        if (open && choosingFile) {
            if (inside(mouseX, mouseY, left + 13, previewTop(), width - 26, previewBottom() - previewTop())) {
                fileScroll = Math.clamp(fileScroll + (delta < 0 ? 3 : -3), 0,
                        Math.max(0, visibleFiles.size() - visibleFileRows()));
                if (!visibleFiles.isEmpty()) selectedFile = Math.clamp(selectedFile, fileScroll,
                        Math.min(visibleFiles.size() - 1, fileScroll + visibleFileRows() - 1));
            }
            return;
        }
        if (!open || document == null || !inside(mouseX, mouseY, left + 13, previewTop(),
                width - 26, previewBottom() - previewTop())) return;
        scroll = Math.clamp(scroll + (delta < 0 ? 3 : -3), 0,
                Math.max(0, wrappedPreview(Minecraft.getInstance().font).size() - visibleRows()));
    }

    public void keyPressed(int key, int scanCode, int modifiers, List<String> recipes, boolean wrapper) {
        if (!open) return;
        if (Screen.hasControlDown() && key == GLFW.GLFW_KEY_F && !choosingFile && !managingBlocks) {
            if (document == null) {
                message =PlayerText.tr("请先读取目标脚本，再使用查找。");
                return;
            }
            findOpen = !findOpen;
            clearFocus();
            if (findOpen) {
                findBox.setValue(findText);
                findBox.setFocused(true);
            }
            return;
        }
        if (choosingFile) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                if (pathBox.isFocused()) readDocument();
                else chooseFile(selectedFile);
            } else if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
                selectFileRow(selectedFile + (key == GLFW.GLFW_KEY_UP ? -1 : 1));
            } else if (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN) {
                selectFileRow(selectedFile + (key == GLFW.GLFW_KEY_PAGE_UP ? -visibleFileRows() : visibleFileRows()));
            } else if (key == GLFW.GLFW_KEY_TAB) {
                boolean pathFocused = pathBox.isFocused();
                clearFocus();
                if (pathFocused) searchBox.setFocused(true);
                else pathBox.setFocused(true);
            } else if (pathBox.isFocused()) pathBox.keyPressed(key, scanCode, modifiers);
            else if (searchBox.isFocused()) searchBox.keyPressed(key, scanCode, modifiers);
            return;
        }
        if (findOpen) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                findOpen = false;
                clearFocus();
            } else if (Screen.hasControlDown() && key == GLFW.GLFW_KEY_G) {
                findNext(Screen.hasShiftDown() ? -1 : 1);
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                findNext(Screen.hasShiftDown() ? -1 : 1);
            } else if (findBox != null && findBox.isFocused()) {
                findBox.keyPressed(key, scanCode, modifiers);
            }
            return;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (managingBlocks && editingBlock && blockEditor != null && blockEditor.isFocused()) {
                if (Screen.hasControlDown()) saveSelectedBlock();
                else blockEditor.keyPressed(key, scanCode, modifiers);
            }
            else if (managingBlocks) readDocument();
            else if (Screen.hasControlDown()) insert(recipes, wrapper);
            else if (lineBox != null && lineBox.isFocused()) locateLine();
            else readDocument();
            return;
        }
        if (key == GLFW.GLFW_KEY_TAB && pathBox != null && lineBox != null) {
            boolean pathFocused = pathBox.isFocused();
            clearFocus();
            if (pathFocused) lineBox.setFocused(true);
            else pathBox.setFocused(true);
            return;
        }
        if (pathBox != null && pathBox.isFocused()) pathBox.keyPressed(key, scanCode, modifiers);
        else if (lineBox != null && lineBox.isFocused()) lineBox.keyPressed(key, scanCode, modifiers);
        else if (managingBlocks && editingBlock && blockEditor != null) blockEditor.keyPressed(key, scanCode, modifiers);
        else if (document != null && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN)) {
            if (managingBlocks) selectBlock(selectedBlock + (key == GLFW.GLFW_KEY_UP ? -1 : 1));
            else selectLine(Math.clamp(parsedLine() + (key == GLFW.GLFW_KEY_UP ? -1 : 1), 1, document.lines().size() + 1));
        }
    }

    public boolean charTyped(char character, int modifiers) {
        if (!open) return false;
        if (findOpen && findBox != null && findBox.isFocused()) {
            findBox.charTyped(character, modifiers);
            return true;
        }
        if (choosingFile && searchBox.isFocused()) {
            searchBox.charTyped(character, modifiers);
            return true;
        }
        if (pathBox != null && pathBox.isFocused()) {
            pathBox.charTyped(character, modifiers);
            return true;
        }
        if (managingBlocks && editingBlock && blockEditor != null && blockEditor.isFocused()) {
            return blockEditor.charTyped(character, modifiers);
        }
        if (lineBox != null && lineBox.isFocused()) {
            lineBox.charTyped(character, modifiers);
            return true;
        }
        return false;
    }

    private void readDocument() {
        choosingFile = false;
        if (searchBox != null) searchBox.setFocused(false);
        RecipeScriptFiles.Document previous = document;
        document = null;
        refreshFindMatches(false);
        try {
            Path path = targetPath();
            document = RecipeScriptFiles.read(path);
            refreshBlocks();
            refreshFindMatches(true);
            int line;
            if (previous != null && previous.path().equals(document.path())) line = Math.clamp(parsedLine(), 1, document.lines().size() + 1);
            else if (pathText.equals(savedPath) && savedLine > 0) line = Math.clamp(savedLine, 1, document.lines().size() + 1);
            else line = document.lines().size() + 1;
            selectLine(line);
            if (findOpen) refreshFindMatches(true);
            if (!findOpen || findText.isBlank()) {
                message =document.exists() ? PlayerText.tr("已读取 %s 行；点击行号选择位置。", document.lines().size()) : PlayerText.tr("文件尚不存在，插入时会创建。");
            }
            saveSettings();
        } catch (IOException | RuntimeException exception) {
            document = null;
            recipeBlocks = List.of();
            refreshFindMatches(false);
            message =PlayerText.tr("读取失败：%s", detail(exception));
        }
    }

    private void refreshBlocks() {
        recipeBlocks = document == null ? List.of() : RecipeScriptBlocks.parse(document.lines());
        if (recipeBlocks.isEmpty()) {
            selectedBlock = 0;
            editingBlock = false;
            blockEditor = null;
        } else {
            selectedBlock = Math.clamp(selectedBlock, 0, recipeBlocks.size() - 1);
            if (editingBlock) {
                blockEditorText = recipeBlocks.get(selectedBlock).code();
                blockEditor = null;
            }
        }
    }

    private void selectBlock(int index) {
        if (recipeBlocks.isEmpty()) return;
        selectedBlock = Math.clamp(index, 0, recipeBlocks.size() - 1);
        editingBlock = false;
        blockEditor = null;
        scroll = Math.clamp(visualRowForSourceLine(recipeBlocks.get(selectedBlock).startLine()), 0,
                Math.max(0, wrappedPreview(Minecraft.getInstance().font).size() - visibleRows()));
    }

    private void selectBlockForLine(int line) {
        for (int index = 0; index < recipeBlocks.size(); index++) {
            RecipeScriptBlocks.Block block = recipeBlocks.get(index);
            if (line >= block.startLine() && line <= block.endLine()) {
                selectBlock(index);
                return;
            }
        }
    }

    private void saveSelectedBlock() {
        if (document == null || recipeBlocks.isEmpty() || selectedBlock < 0 || selectedBlock >= recipeBlocks.size()) {
            message =PlayerText.tr("没有可编辑的配方代码块。");
            return;
        }
        RecipeScriptBlocks.Block selected = recipeBlocks.get(selectedBlock);
        RecipeCreatorOverlay.importEditedScriptBlock(selected, blockEditorText);
        editingBlock = false;
        blockEditor = null;
        message =PlayerText.tr("编辑后的代码块已放入左侧暂存区；原脚本未修改。");
    }

    private int findBlockAtLine(int line) {
        for (int index = 0; index < recipeBlocks.size(); index++) {
            RecipeScriptBlocks.Block block = recipeBlocks.get(index);
            if (line >= block.startLine() && line <= block.endLine()) return index;
        }
        return Math.clamp(selectedBlock, 0, Math.max(0, recipeBlocks.size() - 1));
    }

    private void deleteSelectedBlock() {
        if (document == null || recipeBlocks.isEmpty()) return;
        RecipeScriptBlocks.Block selected = recipeBlocks.get(selectedBlock);
        try {
            RecipeScriptFiles.EditResult result = RecipeScriptFiles.deleteLines(document,
                    selected.startLine(), selected.endLine());
            document = result.document();
            editingBlock = false;
            blockEditor = null;
            refreshBlocks();
            refreshFindMatches(false);
            selectedBlock = Math.clamp(selectedBlock, 0, Math.max(0, recipeBlocks.size() - 1));
            message =PlayerText.tr("已删除所选配方块；原文件备份为 %s", result.backupPath().getFileName());
        } catch (IOException | RuntimeException exception) {
            message =PlayerText.tr("删除代码块失败：%s；请重新读取脚本。", detail(exception));
        }
    }

    public JeiDeleteResult deleteRecipeBlocksByIds(List<ResourceLocation> ids) {
        if (document == null || recipeBlocks.isEmpty()) {
            return new JeiDeleteResult(0, ids == null ? List.of() : ids, 0);
        }
        Map<Integer, RecipeScriptBlocks.Block> matches = new LinkedHashMap<>();
        List<ResourceLocation> unmatched = new ArrayList<>();
        int alreadyRemoved = 0;
        if (ids != null) for (ResourceLocation id : ids) {
            int index = RecipeScriptBlocks.findById(recipeBlocks, id);
            if (index < 0 && RecipeScriptBlocks.hasRemovalForId(document.lines(), id)) alreadyRemoved++;
            else if (index < 0) unmatched.add(id);
            else matches.put(index, recipeBlocks.get(index));
        }
        if (matches.isEmpty()) return new JeiDeleteResult(0, unmatched, alreadyRemoved);
        List<RecipeScriptBlocks.Block> descending = matches.values().stream()
                .sorted(Comparator.comparingInt(RecipeScriptBlocks.Block::startLine).reversed()).toList();
        try {
            List<int[]> ranges = descending.stream()
                    .map(block -> new int[]{block.startLine(), block.endLine()}).toList();
            RecipeScriptFiles.EditResult result = RecipeScriptFiles.deleteRanges(document, ranges);
            document = result.document();
            editingBlock = false;
            blockEditor = null;
            refreshBlocks();
            refreshFindMatches(false);
            message =PlayerText.tr("已按 JEI 配方 ID 删除 %s 个代码块；原文件备份为 %s", matches.size(), result.backupPath().getFileName());
            return new JeiDeleteResult(matches.size(), unmatched, alreadyRemoved);
        } catch (IOException | RuntimeException exception) {
            message =PlayerText.tr("JEI 删除代码块失败：%s；请重新读取脚本。", detail(exception));
            return new JeiDeleteResult(0, ids == null ? List.of() : ids, 0);
        }
    }

    private void locateLine() {
        if (document == null) {
            message =PlayerText.tr("请先读取目标文件。");
            return;
        }
        int selected = parsedLine();
        if (selected < 1 || selected > document.lines().size() + 1) {
            message =PlayerText.tr("行号需要在 1 到 %s 之间。", (document.lines().size() + 1));
            return;
        }
        selectLine(selected);
    }

    private void selectLine(int line) {
        lineText = Integer.toString(line);
        if (lineBox != null) lineBox.setValue(lineText);
        int visualLine = visualRowForSourceLine(line);
        if (visualLine < scroll) scroll = visualLine;
        if (visualLine >= scroll + visibleRows()) scroll = visualLine - visibleRows() + 1;
        scroll = Math.clamp(scroll, 0,
                Math.max(0, wrappedPreview(Minecraft.getInstance().font).size() - visibleRows()));
        message =PlayerText.tr("将在第 %s 行前插入；原文件内容会保留。", line);
        saveSettings();
    }

    private void refreshFindMatches(boolean jumpToFirst) {
        String query = findText == null ? "" : findText.strip();
        if (query.isEmpty() || document == null) {
            findMatches = List.of();
            findMatchesByLine = Map.of();
            findMatchIndex = 0;
            return;
        }
        List<FindMatch> matches = new ArrayList<>();
        Map<Integer, List<FindMatch>> matchesByLine = new LinkedHashMap<>();
        for (int index = 0; index < document.lines().size(); index++) {
            String line = document.lines().get(index).replace("\t", "    ");
            for (int offset = 0; offset <= line.length() - query.length(); offset++) {
                if (line.regionMatches(true, offset, query, 0, query.length())) {
                    FindMatch match = new FindMatch(index + 1, offset, offset + query.length());
                    matches.add(match);
                    matchesByLine.computeIfAbsent(index + 1, ignored -> new ArrayList<>()).add(match);
                }
            }
        }
        findMatches = List.copyOf(matches);
        Map<Integer, List<FindMatch>> immutableMatchesByLine = new LinkedHashMap<>();
        matchesByLine.forEach((line, lineMatches) -> immutableMatchesByLine.put(line, List.copyOf(lineMatches)));
        findMatchesByLine = Map.copyOf(immutableMatchesByLine);
        findMatchIndex = Math.clamp(findMatchIndex, 0, Math.max(0, findMatches.size() - 1));
        if (jumpToFirst && !findMatches.isEmpty()) {
            findMatchIndex = 0;
            scrollToFindMatch();
        } else if (jumpToFirst && !query.isEmpty()) {
            message =PlayerText.tr("没有找到匹配行。");
        }
    }

    private void findNext(int direction) {
        if (findMatches.isEmpty()) return;
        findMatchIndex = Math.floorMod(findMatchIndex + direction, findMatches.size());
        scrollToFindMatch();
    }

    private void scrollToFindMatch() {
        if (findMatches.isEmpty()) return;
        FindMatch match = findMatches.get(findMatchIndex);
        int visualLine = visualRowForFindMatch(match);
        scroll = Math.clamp(visualLine, 0,
                Math.max(0, wrappedPreview(Minecraft.getInstance().font).size() - visibleRows()));
        message =PlayerText.tr("查找结果 %s / %s，位于第 %s 行。", (findMatchIndex + 1), findMatches.size(), match.sourceLine());
    }

    private int visualRowForSourceLine(int sourceLine) {
        List<PreviewLine> lines = wrappedPreview(Minecraft.getInstance().font);
        for (int index = 0; index < lines.size(); index++) {
            if (lines.get(index).sourceLine() >= sourceLine) return index;
        }
        return Math.max(0, lines.size() - 1);
    }

    private int visualRowForFindMatch(FindMatch match) {
        List<PreviewLine> lines = wrappedPreview(Minecraft.getInstance().font);
        int firstLineRow = -1;
        for (int index = 0; index < lines.size(); index++) {
            PreviewLine line = lines.get(index);
            if (line.sourceLine() != match.sourceLine()) continue;
            if (firstLineRow < 0) firstLineRow = index;
            int segmentStart = line.sourceColumnStart();
            int segmentEnd = segmentStart + line.text().length();
            if (match.startColumn() >= segmentStart && match.startColumn() < segmentEnd) return index;
        }
        return Math.max(0, firstLineRow);
    }

    private void insert(List<String> recipes, boolean wrapper) {
        if (recipes.isEmpty()) {
            message =PlayerText.tr("当前筛选没有暂存配方，请先生成配方。");
            return;
        }
        if (document == null) {
            message =PlayerText.tr("请先读取目标文件，再选择插入位置。");
            return;
        }
        try {
            Path selectedPath = targetPath();
            if (Files.exists(selectedPath)) selectedPath = selectedPath.toRealPath();
            if (!document.path().equals(selectedPath)) {
                document = null;
                message =PlayerText.tr("目标路径已改变，请重新读取文件。");
                return;
            }
            int selected = parsedLine();
            if (selected < 1 || selected > document.lines().size() + 1) {
                message =PlayerText.tr("请选择有效行号；末尾行号为 %s。", (document.lines().size() + 1));
                return;
            }
            // Inserting before the closing line of an existing recipe would splice new statements into
            // that recipe's object literal and break the whole script. Move such a point after the block.
            int insertLine = RecipeScriptFiles.safeInsertLine(document.lines(), selected);
            String adjustment = "";
            if (insertLine != selected) {
                adjustment = PlayerText.tr("；原第 ") + PlayerText.tr("%s 行位于已有配方代码块内部，已改为第 %s 行", selected, insertLine);
                selectLine(Math.min(insertLine, document.lines().size() + 1));
            }
            RecipeScriptFiles.InsertResult result = RecipeScriptFiles.insert(document, insertLine,
                    RecipeSnippetGenerator.wrapFragments(recipes, wrapper));
            document = result.document();
            refreshBlocks();
            refreshFindMatches(false);
            selectLine(Math.clamp(result.nextLine(), 1, document.lines().size() + 1));
            message =PlayerText.tr("已插入 %s 行%s%s", result.insertedLineCount(), (result.backupPath() == null ? "。" : PlayerText.tr("；原文件已备份为 .bak。")), adjustment);
            RecipeCreatorOverlay.onStagedRecipesInsertedIntoScript();
            clearFocus();
            saveSettings();
        } catch (IOException | RuntimeException exception) {
            document = null;
            refreshFindMatches(false);
            message =PlayerText.tr("插入失败：%s；请重新读取文件。", detail(exception));
        }
    }

    public String reloadScriptsAndRecipes() {
        if (editingBlock) {
            message =PlayerText.tr("先保存代码块，再重载脚本与配方。");
            return message;
        }
        Minecraft minecraft = Minecraft.getInstance();
        var server = minecraft.getSingleplayerServer();
        if (server == null) {
            message =PlayerText.tr("未连接本地世界；多人服请由服务端管理员执行脚本重载。");
            RecipeCreatorOverlay.reportScriptReloadResult(message, false);
            return message;
        }
        message =PlayerText.tr("正在重载数据包、KubeJS 脚本与配方…");
        server.execute(() -> {
            int previousErrors;
            try {
                previousErrors = serverScriptErrorCount();
            } catch (ReflectiveOperationException exception) {
                previousErrors = -1;
            }
            int errorBaseline = previousErrors;
            try {
                server.reloadResources(server.getPackRepository().getSelectedIds())
                        .whenComplete((ignored, failure) -> server.execute(() -> {
                            int errors;
                            try {
                                errors = newServerScriptErrorCount(errorBaseline, serverScriptErrorCount());
                            } catch (ReflectiveOperationException exception) {
                                finishReload(minecraft, -1, failure == null ? exception : failure);
                                return;
                            }
                            finishReload(minecraft, errors, failure);
                        }));
            } catch (Throwable throwable) {
                finishReload(minecraft, -1, throwable);
            }
        });
        return message;
    }

    private static int newServerScriptErrorCount(int previousErrors, int currentErrors) {
        if (previousErrors < 0 || currentErrors < 0) return -1;
        // KubeJS may retain earlier ConsoleJS errors across reloads, or clear the collection.
        // Count only newly-added errors in the first case, and the fresh collection in the second.
        return currentErrors >= previousErrors ? currentErrors - previousErrors : currentErrors;
    }

    private void finishReload(Minecraft minecraft, int errorCount, Throwable failure) {
        minecraft.execute(() -> {
            boolean success = failure == null && errorCount == 0;
            String resultMessage;
            if (failure != null) {
                resultMessage =PlayerText.tr("重载失败：%s", detail(failure));
            } else if (errorCount < 0) {
                resultMessage =PlayerText.tr("重载完成，但无法读取 KubeJS 错误状态。");
            } else if (errorCount > 0) {
                resultMessage =PlayerText.tr("重载完成，但发现 %s 个 KubeJS 错误；请查看加载日志。", errorCount);
            } else {
                resultMessage =PlayerText.tr("脚本与配方重载成功，无报错。");
            }
            message = resultMessage;
            RecipeCreatorOverlay.reportScriptReloadResult(resultMessage, success);
        });
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static int serverScriptErrorCount() throws ReflectiveOperationException {
        Class<?> scriptType = Class.forName("dev.latvian.mods.kubejs.script.ScriptType");
        Object serverType = Enum.valueOf((Class<? extends Enum>) scriptType.asSubclass(Enum.class), "SERVER");
        Object console = scriptType.getField("console").get(serverType);
        Object errors = console.getClass().getField("errors").get(console);
        if (errors instanceof Collection<?> collection) return collection.size();
        if (errors instanceof Map<?, ?> map) return map.size();
        throw new ReflectiveOperationException("KubeJS console error collection is unavailable");
    }

    private int parsedLine() {
        try {
            return Integer.parseInt(lineText);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private int previewTop() {
        return top + (managingBlocks ? 170 : 159);
    }

    private int previewBottom() {
        return top + height - previewBottomInset;
    }

    private static final int FOOTER_LINE = 11;

    private void layoutInsertFooter(Font font, boolean includeWrapper) {
        // visibleRows depends on previewBottomInset, and the position line includes that
        // range. Two passes settle the inset if wrapping changes the preview height.
        layoutInsertFooterPass(font, includeWrapper);
        layoutInsertFooterPass(font, includeWrapper);
    }

    private void layoutInsertFooterPass(Font font, boolean includeWrapper) {
        int textWidth = Math.max(1, width - 28);
        footerPositionLines = WorkshopWidgets.wrapped(font, previewPositionText(font), textWidth);
        String hint = choosingFile ? PlayerText.tr("文件来源：kubejs/server_scripts（包含子文件夹）")
                : managingBlocks ? PlayerText.tr("保存编辑会将代码块放入左侧暂存区；删除只移除配方语句，空事件外壳会自动清理。")
                : includeWrapper ? tr("insert.hint_wrapped") : tr("insert.hint_bare");
        footerHintLines = WorkshopWidgets.wrapped(font, hint, textWidth);
        String status = choosingFile ? fileListMessage : message;
        footerStatusLines = WorkshopWidgets.wrapped(font, status == null ? "" : status, textWidth);

        int statusLines = Math.max(1, footerStatusLines.size());
        int hintLines = Math.max(1, footerHintLines.size());
        int positionLines = Math.max(1, footerPositionLines.size());

        int statusLastOffset = 60;
        statusFirstOffset = statusLastOffset + (statusLines - 1) * FOOTER_LINE;
        int hintLastOffset = statusFirstOffset + 14;
        hintFirstOffset = hintLastOffset + (hintLines - 1) * FOOTER_LINE;
        int positionLastOffset = hintFirstOffset + 10;
        positionFirstOffset = positionLastOffset + (positionLines - 1) * FOOTER_LINE;
        previewBottomInset = positionFirstOffset + 3;
    }

    private String previewPositionText(Font font) {
        if (choosingFile) {
            if (visibleFiles.isEmpty()) return "";
            return PlayerText.tr("%s–%s / %s  滚轮或拖动滚动条", (fileScroll + 1),
                    Math.min(visibleFiles.size(), fileScroll + visibleFileRows()), visibleFiles.size());
        }
        if (managingBlocks && editingBlock) return "";
        if (document == null) return "";
        List<PreviewLine> lines = wrappedPreview(font);
        return PlayerText.tr("%s / 共 %s 行  ·  长代码按语法边界换行 · 滚轮或拖动滚动条",
                previewRange(lines, scroll, visibleRows()), document.lines().size());
    }

    private void drawFooterLines(GuiGraphics graphics, Font font, List<String> lines, int firstOffset, int color) {
        int y = top + height - firstOffset;
        for (String line : lines) {
            graphics.drawString(font, line, left + 14, y, color, false);
            y += FOOTER_LINE;
        }
    }

    private int visibleRows() {
        return Math.max(1, (previewBottom() - previewTop() - 8) / LINE_HEIGHT);
    }

    public boolean mouseDragged(double mouseY, int button) {
        if (!open || button != 0 || !scrollerDragging) return false;
        movePreviewScroller(mouseY);
        return true;
    }

    public boolean mouseReleased(int button) {
        boolean released = open && button == 0 && scrollerDragging;
        if (button == 0) scrollerDragging = false;
        return released;
    }

    private void drawPreviewScroller(GuiGraphics graphics, int maxScroll, int currentScroll) {
        int trackTop = previewTop() + 4;
        int trackBottom = previewBottom() - 4;
        int trackHeight = Math.max(SCROLLER_HEIGHT, trackBottom - trackTop);
        int travel = trackHeight - SCROLLER_HEIGHT;
        int handleY = trackTop;
        if (maxScroll > 0 && travel > 0) {
            handleY += Math.round(travel * (Math.clamp(currentScroll, 0, maxScroll) / (float) maxScroll));
        }
        LdlibUiStyle.drawSmallScroller(graphics, scrollerX(), handleY, maxScroll > 0);
    }

    private boolean handlePreviewScrollerClick(double mouseX, double mouseY) {
        int maxScroll = currentMaxScroll();
        if (maxScroll <= 0) return false;
        int trackTop = previewTop() + 4;
        int trackBottom = previewBottom() - 4;
        int trackHeight = Math.max(SCROLLER_HEIGHT, trackBottom - trackTop);
        if (!inside(mouseX, mouseY, scrollerX() - 3, trackTop, SCROLLER_HIT_WIDTH, trackHeight)) return false;

        int travel = trackHeight - SCROLLER_HEIGHT;
        int current = currentScroll();
        int handleY = trackTop + (travel <= 0 ? 0
                : Math.round(travel * (Math.clamp(current, 0, maxScroll) / (float) maxScroll)));
        if (mouseY >= handleY && mouseY < handleY + SCROLLER_HEIGHT) {
            scrollerDragging = true;
            scrollerDragOffset = (int) mouseY - handleY;
        } else {
            int step = Math.max(1, currentVisibleRows() - 1);
            setCurrentScroll(current + (mouseY < handleY ? -step : step), maxScroll);
        }
        return true;
    }

    private void movePreviewScroller(double mouseY) {
        int maxScroll = currentMaxScroll();
        int trackTop = previewTop() + 4;
        int trackBottom = previewBottom() - 4;
        int trackHeight = Math.max(SCROLLER_HEIGHT, trackBottom - trackTop);
        int travel = trackHeight - SCROLLER_HEIGHT;
        if (maxScroll <= 0 || travel <= 0) {
            setCurrentScroll(0, maxScroll);
            return;
        }
        double offset = Math.clamp(mouseY - scrollerDragOffset - trackTop, 0, travel);
        setCurrentScroll((int) Math.round(offset / travel * maxScroll), maxScroll);
    }

    private int currentMaxScroll() {
        return choosingFile ? Math.max(0, visibleFiles.size() - visibleFileRows())
                : document == null ? 0 : Math.max(0,
                wrappedPreview(Minecraft.getInstance().font).size() - visibleRows());
    }

    private int currentScroll() {
        return choosingFile ? fileScroll : scroll;
    }

    private int currentVisibleRows() {
        return choosingFile ? visibleFileRows() : visibleRows();
    }

    private void setCurrentScroll(int value, int maxScroll) {
        int clamped = Math.clamp(value, 0, maxScroll);
        if (choosingFile) {
            fileScroll = clamped;
            if (!visibleFiles.isEmpty()) selectedFile = Math.clamp(selectedFile, fileScroll,
                    Math.min(visibleFiles.size() - 1, fileScroll + visibleFileRows() - 1));
        } else {
            scroll = clamped;
        }
    }

    private int scrollerX() {
        return left + width - 22;
    }

    private void loadSettings() {
        if (settingsLoaded) return;
        settingsLoaded = true;
        Properties values = new Properties();
        try {
            Path config = configPath();
            if (Files.isRegularFile(config)) {
                try (InputStream input = Files.newInputStream(config)) {
                    values.load(input);
                }
                pathText = values.getProperty("script_path", DEFAULT_PATH);
                lineText = values.getProperty("before_line", "1");
                savedLine = parsedLine();
                savedPath = pathText;
            }
        } catch (IOException | RuntimeException ignored) {
            pathText = DEFAULT_PATH;
            lineText = "1";
        }
    }

    private void saveSettings() {
        if (!settingsLoaded) return;
        Properties values = new Properties();
        values.setProperty("script_path", pathText);
        values.setProperty("before_line", lineText);
        savedPath = pathText;
        savedLine = parsedLine();
        Path temporary = null;
        try {
            Path config = configPath();
            Files.createDirectories(config.getParent());
            temporary = Files.createTempFile(config.getParent(), "kubejs-hand-copy-insert-", ".tmp");
            try (OutputStream output = Files.newOutputStream(temporary)) {
                values.store(output, "KubeJS Recipe Studio script insertion settings");
            }
            try {
                Files.move(temporary, config, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, config, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException ignored) {
            // Session settings remain usable when the config folder is read-only.
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // A leftover temporary config must not interrupt editing.
                }
            }
        }
    }

    private static Path configPath() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("kubejs_hand_copy_insert.properties");
    }


    private void recordInsertField(EditBox box, int x, int y, int width, int height) {
        String key = box == pathBox ? "path" : box == lineBox ? "line" : box == searchBox ? "search" : "find";
        String value = box == null ? "" : box.getValue();
        WorkshopInsertPanel.recordField(key, x, y, width, height, value, next -> {
            if (box != null && !box.getValue().equals(next == null ? "" : next)) box.setValue(next == null ? "" : next);
        });
    }

    private static void drawField(GuiGraphics graphics, EditBox box, int x, int y, int width, int height,
                                  int mouseX, int mouseY) {
        if (ldlibDecorations && painting != null) {
            painting.recordInsertField(box, x, y, width, height);
            return;
        }
        LdlibUiStyle.positionTextField(box, x, y, width, height);
        LdlibUiStyle.drawTextFieldBackground(graphics, x, y, width, height, box.isFocused());
        box.render(graphics, mouseX, mouseY, 0.0F);
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("screen.kubejs_hand_copy." + key, args).getString();
    }

    static int insertFooterActionX(int left, int width) {
        return left + width - INSERT_FOOTER_RIGHT_MARGIN - INSERT_FOOTER_ACTION_WIDTH;
    }

    static int insertFooterReloadX(int left, int width) {
        return insertFooterActionX(left, width) - INSERT_FOOTER_GAP - INSERT_FOOTER_RELOAD_WIDTH;
    }

    /** Width available for the selected-block line before the Back to insert button. */
    static int selectedBlockRowWidth(int width) {
        return Math.max(40, width - 150);
    }

    private static void drawButton(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                                   String text, int mouseX, int mouseY, boolean enabled) {
        if (ldlibDecorations) {
            WorkshopInsertPanel.recordButton(x, y, width, height, text);
            return;
        }
        boolean hovered = enabled && inside(mouseX, mouseY, x, y, width, height);
        LdlibUiStyle.drawButtonBackground(graphics, x, y, width, height, hovered, enabled);
        LdlibUiStyle.drawButtonText(graphics, font, text, x, y, width, height, hovered, enabled);
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static String clipped(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    private static String detail(Throwable exception) {
        return exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
    }
}
