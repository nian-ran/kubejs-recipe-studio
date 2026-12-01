package cn.howxu.kubejshandcopy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Objects;

public final class RecipeStageStore {
    private static final int VERSION = 5;
    private static final long MAX_BYTES = 8L * 1024L * 1024L;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public record Entry(String fragment, String recipeId, String type, String originalRecipeType,
                        RecipeDependencyModel.Definition definition, RecipeEditorDraft draft) {
        public Entry(String fragment, String recipeId, String type, String originalRecipeType,
                     RecipeDependencyModel.Definition definition) {
            this(fragment, recipeId, type, originalRecipeType, definition, null);
        }

        public Entry {
            fragment = Objects.requireNonNullElse(fragment, "");
            recipeId = Objects.requireNonNullElse(recipeId, "");
            type = Objects.requireNonNullElse(type, "");
            originalRecipeType = Objects.requireNonNullElse(originalRecipeType, "");
        }
    }

    public record Snapshot(List<Entry> entries, String copyFilter, boolean includeEventWrapper,
                           Entry undoEntry, int undoIndex, RecipeEditorDraft editorDraft,
                           int editorDraftEditingIndex, String editorDraftBaseFragment, boolean organizeOutput) {
        public Snapshot(List<Entry> entries, String copyFilter, boolean includeEventWrapper) {
            this(entries, copyFilter, includeEventWrapper, null, -1, null, -1, "", false);
        }

        public Snapshot(List<Entry> entries, String copyFilter, boolean includeEventWrapper,
                        Entry undoEntry, int undoIndex) {
            this(entries, copyFilter, includeEventWrapper, undoEntry, undoIndex, null, -1, "", false);
        }

        public Snapshot {
            entries = List.copyOf(entries == null ? List.of() : entries);
            copyFilter = Objects.requireNonNullElse(copyFilter, "");
            editorDraftBaseFragment = Objects.requireNonNullElse(editorDraftBaseFragment, "");
            if (undoEntry == null) undoIndex = -1;
            else undoIndex = Math.max(0, undoIndex);
            if (editorDraft == null) {
                editorDraftEditingIndex = -1;
                editorDraftBaseFragment = "";
            } else {
                editorDraftEditingIndex = Math.max(-1, editorDraftEditingIndex);
            }
        }
    }

    private record StoredData(int version, List<Entry> entries, String copyFilter, boolean includeEventWrapper,
                              Entry undoEntry, int undoIndex, RecipeEditorDraft editorDraft,
                              Integer editorDraftEditingIndex, String editorDraftBaseFragment,
                              boolean organizeOutput) { }

    private RecipeStageStore() { }

    public static synchronized Snapshot load() throws IOException {
        Path path = file();
        if (!Files.isRegularFile(path)) return new Snapshot(List.of(), "", true);
        long size = Files.size(path);
        if (size > MAX_BYTES) throw new IOException(PlayerText.tr("暂存文件超过 8 MiB，已停止读取"));
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            StoredData data = GSON.fromJson(reader, StoredData.class);
            if (data == null || data.version() < 1 || data.version() > VERSION) {
                throw new IOException(PlayerText.tr("暂存文件版本无效"));
            }
            List<Entry> entries = data.entries() == null ? List.of() : data.entries().stream()
                    .filter(Objects::nonNull).toList();
            Entry undoEntry = data.version() >= 2 ? data.undoEntry() : null;
            int undoIndex = data.version() >= 2 ? data.undoIndex() : -1;
            RecipeEditorDraft editorDraft = data.version() >= 4 ? data.editorDraft() : null;
            int editorDraftEditingIndex = data.editorDraftEditingIndex() == null
                    ? -1 : data.editorDraftEditingIndex();
            String editorDraftBaseFragment = data.version() >= 4 ? data.editorDraftBaseFragment() : "";
            return new Snapshot(entries, data.copyFilter(), data.includeEventWrapper(), undoEntry, undoIndex,
                    editorDraft, editorDraftEditingIndex, editorDraftBaseFragment,
                    data.version() >= 5 && data.organizeOutput());
        } catch (RuntimeException exception) {
            throw new IOException(PlayerText.tr("暂存文件格式无效"), exception);
        }
    }

    public static synchronized void save(Snapshot snapshot) throws IOException {
        Path path = file();
        Path temporary = null;
        try {
            Files.createDirectories(path.getParent());
            if (Files.isRegularFile(path)) {
                Files.copy(path, path.resolveSibling(path.getFileName() + ".bak"),
                        StandardCopyOption.REPLACE_EXISTING);
            }
            temporary = Files.createTempFile(path.getParent(), "kubejs-hand-copy-stage-", ".tmp");
            try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                GSON.toJson(new StoredData(VERSION, snapshot.entries(), snapshot.copyFilter(),
                        snapshot.includeEventWrapper(), snapshot.undoEntry(), snapshot.undoIndex(),
                        snapshot.editorDraft(), snapshot.editorDraftEditingIndex(),
                        snapshot.editorDraftBaseFragment(), snapshot.organizeOutput()), writer);
            }
            if (Files.size(temporary) > MAX_BYTES) throw new IOException(PlayerText.tr("暂存数据超过 8 MiB，未覆盖旧文件"));
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // The next save can proceed even if a temporary file remains.
                }
            }
        }
    }

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config")
                .resolve("kubejs_hand_copy_staging.json");
    }
}
