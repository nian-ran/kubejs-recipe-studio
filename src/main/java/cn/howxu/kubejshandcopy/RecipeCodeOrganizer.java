package cn.howxu.kubejshandcopy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Organizes only editor-generated statements whose ordering can be checked. */
final class RecipeCodeOrganizer {
    private static final Pattern REMOVE = Pattern.compile(
            "^\\s*event\\.remove\\(\\s*\\{\\s*id\\s*:\\s*(['\"])([^'\"]+)\\1\\s*}\\s*\\)\\s*;?\\s*$");

    record Result(List<RecipeStageStore.Entry> entries, int[] oldToNew, int groupedRemovals,
                  int organizedRecipes, int skippedSegments) { }

    private record Unit(int oldIndex, RecipeStageStore.Entry entry, List<String> removals,
                        List<String> removalIds, boolean removalOnly) { }

    private RecipeCodeOrganizer() { }

    static Result organize(List<RecipeStageStore.Entry> entries) {
        List<RecipeStageStore.Entry> output = new ArrayList<>();
        int[] mapping = new int[entries.size()];
        Arrays.fill(mapping, -1);
        List<Unit> segment = new ArrayList<>();
        int[] counts = new int[3];
        for (int i = 0; i < entries.size(); i++) {
            Unit unit = parse(i, entries.get(i));
            if (unit == null) {
                flush(segment, output, mapping, counts);
                mapping[i] = output.size();
                output.add(entries.get(i));
            } else {
                boolean autoId = !unit.removalOnly() && unit.entry().recipeId().isBlank();
                if (autoId && !unit.removals().isEmpty()) {
                    flush(segment, output, mapping, counts);
                    mapping[i] = output.size();
                    output.add(entries.get(i));
                    counts[2]++;
                    continue;
                }
                boolean segmentHasAuto = segment.stream().anyMatch(value -> !value.removalOnly()
                        && value.entry().recipeId().isBlank());
                boolean segmentHasRemovals = segment.stream().anyMatch(value -> !value.removals().isEmpty());
                if ((autoId && segmentHasRemovals) || (!unit.removals().isEmpty() && segmentHasAuto)) {
                    flush(segment, output, mapping, counts);
                }
                segment.add(unit);
            }
        }
        flush(segment, output, mapping, counts);
        return new Result(List.copyOf(output), mapping, counts[0], counts[1], counts[2]);
    }

    private static Unit parse(int index, RecipeStageStore.Entry entry) {
        String source = entry.fragment().replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = source.split("\n", -1);
        if (entry.type().equals(RecipeSnippetGenerator.Type.REMOVE.name())) {
            List<String> removals = new ArrayList<>();
            List<String> ids = new ArrayList<>();
            for (String line : lines) {
                if (line.isBlank()) continue;
                Matcher match = REMOVE.matcher(line);
                if (!match.matches()) return null;
                removals.add(line.strip());
                ids.add(match.group(2));
            }
            return removals.isEmpty() ? null : new Unit(index, entry, removals, ids, true);
        }

        RecipeEditorDraft draft = entry.draft();
        if (draft == null || entry.type().isBlank()
                || entry.type().equals(RecipeSnippetGenerator.Type.EXISTING.name())
                || source.contains("ServerEvents.") || source.contains("=>")
                || source.contains("function")) return null;

        List<String> removals = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        int cursor = 0;
        if (draft.disableOldRecipe()) {
            Set<String> expected = new LinkedHashSet<>(Arrays.asList(draft.oldRecipeIds()));
            while (cursor < lines.length) {
                Matcher match = REMOVE.matcher(lines[cursor]);
                if (!match.matches() || !expected.contains(match.group(2))) break;
                removals.add(lines[cursor].strip());
                ids.add(match.group(2));
                cursor++;
            }
            if (expected.isEmpty() || ids.size() != expected.size()
                    || !new LinkedHashSet<>(ids).equals(expected)) return null;
        }
        String remaining = String.join("\n", Arrays.copyOfRange(lines, cursor, lines.length)).strip();
        if (remaining.isEmpty() || remaining.contains("event.remove")) return null;
        RecipeStageStore.Entry stripped = new RecipeStageStore.Entry(remaining, entry.recipeId(), entry.type(),
                entry.originalRecipeType(), entry.definition(), entry.draft());
        return new Unit(index, stripped, removals, ids, false);
    }

    private static void flush(List<Unit> segment, List<RecipeStageStore.Entry> output,
                              int[] mapping, int[] counts) {
        if (segment.isEmpty()) return;
        Set<String> addedIds = new LinkedHashSet<>();
        boolean unsafe = false;
        boolean autoId = false;
        boolean hasRemovals = false;
        for (Unit unit : segment) {
            if (!unit.removals().isEmpty()) hasRemovals = true;
            if (!unit.removalOnly()) {
                if (unit.entry().recipeId().isBlank()) autoId = true;
                else if (!addedIds.add(unit.entry().recipeId())) unsafe = true;
            }
        }
        if (autoId && hasRemovals) unsafe = true;
        for (Unit unit : segment) {
            for (String id : unit.removalIds()) if (addedIds.contains(id)) unsafe = true;
        }
        if (unsafe) {
            // Preserve the exact original code, including prefixes, when an ID could depend on order.
            for (Unit unit : segment) {
                mapping[unit.oldIndex()] = output.size();
                RecipeStageStore.Entry entry = unit.entry();
                String code = unit.removalOnly() || unit.removals().isEmpty() ? entry.fragment()
                        : String.join("\n", unit.removals()) + "\n" + entry.fragment();
                output.add(new RecipeStageStore.Entry(code, entry.recipeId(), entry.type(),
                        entry.originalRecipeType(), entry.definition(), entry.draft()));
            }
            counts[2]++;
            segment.clear();
            return;
        }
        List<String> removals = new ArrayList<>();
        Map<String, List<Unit>> recipesByType = new LinkedHashMap<>();
        for (Unit unit : segment) {
            removals.addAll(unit.removals());
            if (!unit.removalOnly()) recipesByType.computeIfAbsent(unit.entry().type(), ignored -> new ArrayList<>()).add(unit);
        }
        if (!removals.isEmpty()) {
            int target = output.size();
            output.add(new RecipeStageStore.Entry(String.join("\n", removals), "",
                    RecipeSnippetGenerator.Type.REMOVE.name(), "",
                    new RecipeDependencyModel.Definition("kubejs_hand_copy:organized_removals_" + target,
                            "remove", List.of(), List.of(), ""), null));
            for (Unit unit : segment) if (unit.removalOnly()) mapping[unit.oldIndex()] = target;
            counts[0] += removals.size();
        }
        for (List<Unit> group : recipesByType.values()) {
            for (Unit unit : group) {
                mapping[unit.oldIndex()] = output.size();
                output.add(unit.entry());
                counts[1]++;
            }
        }
        segment.clear();
    }
}
