package cn.howxu.kubejshandcopy;

import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.Collections;
import java.util.IdentityHashMap;

/** Temporarily puts JEI's bookmarked item ingredients first while this mod's editor is open. */
final class JeiBookmarkPinning {
    private static final Logger LOGGER = LoggerFactory.getLogger(JeiBookmarkPinning.class);

    private static Object pinnedFilter;
    private static Field ingredientElementsField;
    private static List<?> originalElements;
    private static List<?> pinnedElements;
    private static List<?> pinnedOrderSnapshot;
    private static List<ItemStack> pinnedBookmarks;
    private static int pinnedCapacity = -1;
    private static boolean warned;

    private JeiBookmarkPinning() {
    }

    static void tick(boolean editorOpen) {
        IJeiRuntime jei = JeiCopyPlugin.runtime();
        if (!editorOpen || jei == null) {
            restore();
            return;
        }

        try {
            Object filter = getJeiIngredientFilter(jei);
            if (filter == null) {
                restore();
                return;
            }

            if (pinnedFilter != null && pinnedFilter != filter) {
                restore();
            }
            boolean firstPin = pinnedFilter == null;
            int capacity = bookmarkCapacity(jei);
            if (capacity == 0) return;

            Field cacheField = findField(filter.getClass(), "ingredientListCached");
            Method getElements = findMethod(filter.getClass(), "getElements");
            @SuppressWarnings("unchecked")
            List<Object> current = (List<Object>) getElements.invoke(filter);

            List<ItemStack> bookmarks = getBookmarkedItemStacks(jei);
            List<?> base;
            if (filter == pinnedFilter && sameElementOrder(current, pinnedOrderSnapshot)) {
                if (sameStacks(bookmarks, pinnedBookmarks) && capacity == pinnedCapacity) return;
                // Only the bookmark set changed; rebuild from the natural JEI order.
                base = originalElements;
            } else {
                // JEI sometimes mutates its cached result list in place after a search.
                // Compare against a snapshot instead of object identity so new search results
                // become the new baseline and cannot be hidden by the previous pinned order.
                base = new ArrayList<>(current);
                pinnedFilter = filter;
                ingredientElementsField = cacheField;
                originalElements = base;
                pinnedElements = null;
                pinnedOrderSnapshot = null;
                pinnedBookmarks = null;
                pinnedCapacity = -1;
            }

            List<?> reordered = moveBookmarksFirst(base, bookmarks, capacity);
            if (sameElementOrder(current, reordered)) {
                originalElements = base;
                pinnedElements = current;
                pinnedOrderSnapshot = new ArrayList<>(current);
                pinnedBookmarks = copyStacks(bookmarks);
                pinnedCapacity = capacity;
                return;
            }

            cacheField.set(filter, reordered);
            pinnedFilter = filter;
            ingredientElementsField = cacheField;
            originalElements = base;
            pinnedElements = reordered;
            pinnedOrderSnapshot = new ArrayList<>(reordered);
            pinnedBookmarks = copyStacks(bookmarks);
            pinnedCapacity = capacity;
            notifyJeiSourceChanged(filter);
            if (firstPin) showFirstIngredientPage(jei);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            restore();
            if (!warned) {
                warned = true;
                LOGGER.warn("Could not temporarily prioritize JEI bookmarks in the ingredient list", exception);
            }
        }
    }

    /** Restore JEI's own list before forwarding keyboard or mouse input back to JEI. */
    static void releaseForJeiInteraction() {
        restore();
    }

    private static Object getJeiIngredientFilter(IJeiRuntime jei) throws ReflectiveOperationException {
        Object filterApi = jei.getIngredientFilter();
        return findField(filterApi.getClass(), "ingredientFilter").get(filterApi);
    }

    private static List<ItemStack> getBookmarkedItemStacks(IJeiRuntime jei) throws ReflectiveOperationException {
        Object bookmarkOverlay = jei.getBookmarkOverlay();
        Object bookmarkList = findMethod(bookmarkOverlay.getClass(), "getBookmarkList").invoke(bookmarkOverlay);
        Object rawElements = findMethod(bookmarkList.getClass(), "getElements").invoke(bookmarkList);
        if (!(rawElements instanceof Iterable<?> elements)) {
            return List.of();
        }

        List<ItemStack> result = new ArrayList<>();
        for (Object element : elements) {
            Object rawTypedIngredient = findMethod(element.getClass(), "getTypedIngredient").invoke(element);
            if (!(rawTypedIngredient instanceof ITypedIngredient<?> typedIngredient)) {
                continue;
            }
            Optional<ItemStack> itemStack = typedIngredient.getItemStack();
            itemStack.ifPresent(stack -> {
                if (!stack.isEmpty()) {
                    result.add(stack.copy());
                }
            });
        }
        return result;
    }

    private static int bookmarkCapacity(IJeiRuntime jei) {
        try {
            Object contents = findField(jei.getIngredientListOverlay().getClass(), "contents")
                    .get(jei.getIngredientListOverlay());
            Object grid = findField(contents.getClass(), "ingredientGrid").get(contents);
            int columns = ((Number) findMethod(grid.getClass(), "getColumnCount").invoke(grid)).intValue();
            return Math.max(0, columns) * 2;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Keep JEI usable on versions whose internal grid layout has changed.
            return Integer.MAX_VALUE;
        }
    }

    private static List<?> moveBookmarksFirst(List<?> source, List<ItemStack> bookmarks, int capacity) throws ReflectiveOperationException {
        if (source.isEmpty() || bookmarks.isEmpty()) {
            return new ArrayList<>(source);
        }

        ClassLoader loader = source.get(0).getClass().getClassLoader();
        Class<?> elementType = Class.forName("mezz.jei.gui.overlay.elements.IElement", false, loader);
        Method getTypedIngredient = elementType.getMethod("getTypedIngredient");
        Set<Object> moved = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Object> prioritized = new ArrayList<>();

        for (ItemStack bookmark : bookmarks) {
            if (prioritized.size() >= capacity) break;
            for (Object element : source) {
                if (moved.contains(element) || !elementType.isInstance(element)) {
                    continue;
                }
                Object rawTypedIngredient = getTypedIngredient.invoke(element);
                if (rawTypedIngredient instanceof ITypedIngredient<?> typedIngredient) {
                    Optional<ItemStack> itemStack = typedIngredient.getItemStack();
                    if (itemStack.isPresent() && ItemStack.isSameItemSameComponents(itemStack.get(), bookmark)) {
                        prioritized.add(element);
                        moved.add(element);
                        break;
                    }
                }
            }
        }

        if (prioritized.isEmpty()) {
            return new ArrayList<>(source);
        }

        List<Object> result = new ArrayList<>(source.size());
        result.addAll(prioritized);
        for (Object element : source) {
            if (!moved.contains(element)) {
                result.add(element);
            }
        }
        return result;
    }

    private static void notifyJeiSourceChanged(Object filter) throws ReflectiveOperationException {
        findMethod(filter.getClass(), "notifyListenersOfChange").invoke(filter);
    }

    private static void showFirstIngredientPage(IJeiRuntime jei) throws ReflectiveOperationException {
        Object overlay = jei.getIngredientListOverlay();
        Object contents = findField(overlay.getClass(), "contents").get(overlay);
        findMethod(contents.getClass(), "updateLayoutToFirstPage").invoke(contents);
    }

    private static void restore() {
        if (pinnedFilter == null || ingredientElementsField == null || originalElements == null || pinnedElements == null) {
            clearState();
            return;
        }

        try {
            Object current = ingredientElementsField.get(pinnedFilter);
            if (current == pinnedElements && sameElementOrder((List<?>) current, pinnedOrderSnapshot)) {
                ingredientElementsField.set(pinnedFilter, originalElements);
                notifyJeiSourceChanged(pinnedFilter);
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            if (!warned) {
                warned = true;
                LOGGER.warn("Could not restore JEI's ingredient ordering after closing the recipe editor", exception);
            }
        } finally {
            clearState();
        }
    }

    private static void clearState() {
        pinnedFilter = null;
        ingredientElementsField = null;
        originalElements = null;
        pinnedElements = null;
        pinnedOrderSnapshot = null;
        pinnedBookmarks = null;
        pinnedCapacity = -1;
    }

    private static boolean sameStacks(List<ItemStack> first, List<ItemStack> second) {
        if (first == null || second == null || first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            if (!ItemStack.isSameItemSameComponents(first.get(i), second.get(i))) {
                return false;
            }
        }
        return true;
    }

    private static List<ItemStack> copyStacks(List<ItemStack> stacks) {
        return stacks.stream().map(ItemStack::copy).toList();
    }

    private static boolean sameElementOrder(List<?> first, List<?> second) {
        if (first == null || second == null) return false;
        if (first.size() != second.size()) {
            return false;
        }
        for (int i = 0; i < first.size(); i++) {
            if (first.get(i) != second.get(i)) {
                return false;
            }
        }
        return true;
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Continue in the superclass.
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... parameterTypes) throws NoSuchMethodException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod(name, parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // Continue in the superclass.
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + name);
    }
}
