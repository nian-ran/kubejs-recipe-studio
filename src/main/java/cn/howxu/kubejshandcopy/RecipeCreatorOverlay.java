package cn.howxu.kubejshandcopy;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class RecipeCreatorOverlay {
    private static final boolean STAGE_ON_LEFT = true;
    private static final int DEFAULT_STAGE_WIDTH = 240;
    private static final int FORM_MIN_WIDTH = 410;
    private static final int MIN_WIDTH = FORM_MIN_WIDTH + DEFAULT_STAGE_WIDTH;
    /** Form-local x where editor helper lines are drawn. */
    static final int EDITOR_HINT_X = 16;
    /**
     * Pixels kept clear on the right of a helper line.
     * The editor canvas clips to the form, and the window border sits on that edge.
     * Wrapping to {@code formWidth - 32} still painted the last glyph of "tag." past
     * the clip. 42px leaves room for that glyph and, at the minimum form width,
     * wraps "a tag." as a whole phrase instead of breaking inside it.
     */
    static final int EDITOR_HINT_RIGHT_GUARD = 42;
    private static final int MIN_HEIGHT = 370;
    private static final int HEADER_BUTTON_HEIGHT = 26;
    private static final int CLOSE_BUTTON_WIDTH = 28;
    private static final int CLEAR_BUTTON_WIDTH = 42;
    private static final int ZOOM_BUTTON_WIDTH = 32;
    private static final int ZOOM_RESET_WIDTH = 50;
    private static final WorkshopModularChrome workshopChrome = new WorkshopModularChrome();
    private static final WorkshopScreenOverlays workshopScreenOverlays = new WorkshopScreenOverlays();
    // Checkbox column must fit the 12px box plus "Remove old" / "禁用旧配方".
    // 76px used to clip the English label under the adjacent "JEI recipes" button.
    private static final int OLD_RECIPE_CHECKBOX_MIN_WIDTH = 96;
    private static final int OLD_RECIPE_SELECT_WIDTH = 70;
    private static final int OLD_RECIPE_CLEAR_WIDTH = 20;
    private static final int OLD_RECIPE_CONTROL_GAP = 4;
    private static final int TYPE_CARD_HEIGHT = 28;
    private static final int TYPE_CARD_GAP = 6;
    private static final int TYPE_GROUP_HEADER_HEIGHT = 20;
    private static final int TYPE_LIST_TOP = 70;
    private static final int TYPE_LIST_BOTTOM_MARGIN = 49;
    private static final int TYPE_SCROLLBAR_WIDTH = 7;
    private static final int TYPE_SCROLLBAR_HIT_WIDTH = 13;
    private static final int TYPE_SCROLLBAR_HANDLE_HEIGHT = 15;
    private static final int MAX_ASSEMBLY_STEPS = 16;
    private static final int VISIBLE_ASSEMBLY_STEPS = 4;
    private static final int ASSEMBLY_STEP_ROW_HEIGHT = 21;
    private static final int COLOR_FRAME = LdlibUiStyle.FRAME;
    private static final int COLOR_FACE = LdlibUiStyle.FACE;
    private static final int COLOR_SLOT = LdlibUiStyle.SLOT;
    private static final int COLOR_SHADOW = LdlibUiStyle.BOTTOM;
    private static final int COLOR_GRID_LINE = LdlibUiStyle.GRID;
    private static final int COLOR_TEXT = LdlibUiStyle.TEXT;
    private static final int COLOR_SECONDARY = LdlibUiStyle.SECONDARY;
    private static final int COLOR_ACCENT = LdlibUiStyle.ACCENT;
    private static final int COLOR_ACTIVE = LdlibUiStyle.ACTIVE;
    private static final Predicate<String> SINGLE_LINE_INPUT = value -> !value.contains("\n") && !value.contains("\r");
    private static final Predicate<String> INTEGER_INPUT = value -> value.isEmpty()
            || value.chars().allMatch(Character::isDigit);
    private static final Predicate<String> DECIMAL_INPUT = value -> value.isEmpty()
            || value.matches("\\d*(\\.\\d*)?");
    private enum Page {
        TYPE_SELECT,
        EDIT
    }

    private enum JeiRecipeSelectionAction {
        NONE,
        REMOVE,
        SCRIPT_BLOCK_DELETE
    }

    private enum InputLayout {
        CRAFTING_3X3,
        CREATE_MECHANICAL_9X9,
        SEQUENCED_ASSEMBLY,
        APPLIED_INSCRIBER,
        APPLIED_TRANSFORM_FLUID,
        APPLIED_TRANSFORM_EXPLOSION,
        EIDOLON_CRUCIBLE,
        EIDOLON_RITUAL,
        EIDOLON_WORKTABLE,
        LIST9,
        BASIN,
        SINGLE,
        TWO,
        SMITHING
    }

    record TypeCardRow(int topOffset, RecipeSnippetGenerator.Type first,
                               RecipeSnippetGenerator.Type second) {
    }

    record TypeGroupLayout(String key, int headerOffset, List<TypeCardRow> rows, int bottomOffset,
                                   List<RecipeSnippetGenerator.Type> matchingTypes) {
    }

    private record MekFieldRow(String label, int idIndex, int amountIndex) {
    }

    private record LycheeFieldRow(String translationKey, int index, boolean numeric) {
    }

    private record IeFieldRow(String translationKey, int index, boolean numeric) {
    }

    private static Screen owner;
    private static Page page = Page.TYPE_SELECT;
    private static RecipeSnippetGenerator.Type type = RecipeSnippetGenerator.Type.SHAPED;
    private static final HoveredIngredient[] inputs = new HoveredIngredient[81];
    private static final HoveredIngredient[] outputs = new HoveredIngredient[32];
    private static final double[] outputChances = new double[32];
    private static final double[] miInputChances = new double[32];
    private static final Set<ResourceLocation> oldRecipeIdsToRemove = new LinkedHashSet<>();
    private static boolean disableOldRecipe;
    private static boolean selectingOldRecipe;
    private static JeiRecipeSelectionAction jeiRecipeSelectionAction = JeiRecipeSelectionAction.NONE;
    private static boolean jeiSelectionScreenSeen;
    private static String oldRecipeSelectionPrompt = "";
    private static int oldRecipeTargetSlot = -1;
    private static String oldRecipeTargetItemId = "";
    private static final List<SequencedAssemblyStep> assemblySteps = new ArrayList<>();
    private static String recipeId = "";
    private static String cookingTime = "200";
    private static String assemblyLoops = "5";
    private static String matterCannonWeight = "1.0";
    private static final String[] mekFields = {"", "1", "", "1", "", "1", ""};
    private static final String[] lycheeFields = {"", "", "1", "1"};
    private static final String[] eidolonFields = {"0", "1", "false", "", "", "", "", "", "0", "0", "0", "0"};
    private static final String[] ieFields = new String[24];
    private static EditBox recipeIdBox;
    private static final Map<String, EditBox> editorTextFields = new LinkedHashMap<>();
    private static boolean idFocused;
    private static boolean timeFocused;
    private static boolean loopsFocused;
    private static boolean matterCannonWeightFocused;
    private static int mekFieldFocused = -1;
    private static int lycheeFieldFocused = -1;
    private static int eidolonFieldFocused = -1;
    private static int ieFieldFocused = -1;
    private static int pickingOutput = -1;
    private static int pickingInput = -1;
    private static final Set<Integer> multiSelectedInputs = new LinkedHashSet<>();
    private static final Set<Integer> multiSelectedOutputs = new LinkedHashSet<>();
    private static boolean selectingInputTag;
    private static List<ResourceLocation> inputTagOptions = List.of();
    private static final Set<Integer> inputTagTargetSlots = new LinkedHashSet<>();
    private static ItemStack inputTagPreview = ItemStack.EMPTY;
    private static int inputTagScroll;
    private static boolean registeringSequenceItem;
    private static boolean choosingSequenceDefaultItem;
    private static final List<String> CREATE_SEQUENCE_DEFAULT_ITEMS = List.of(
            "create:incomplete_precision_mechanism", "create:unprocessed_obsidian_sheet", "create:incomplete_track");
    private static EditBox sequenceItemIdBox;
    private static EditBox sequenceItemNameBox;
    private static int pickingAssemblyStep = -1;
    private static int pickingLycheePredicate = -1;
    private static int assemblyStepScroll;
    private static int heatLevel;
    private static int typeScroll;
    private static boolean typeScrollbarDragging;
    private static int typeScrollbarDragOffset;
    private static String typeSearch = "";
    private static boolean typeSearchFocused;
    private static EditBox typeSearchBox;
    private static final Set<RecipeSnippetGenerator.Type> favoriteRecipeTypes = new LinkedHashSet<>();
    private static final List<RecipeSnippetGenerator.Type> recentRecipeTypes = new ArrayList<>();
    private static final Set<String> collapsedTypeGroups = new LinkedHashSet<>();
    private static final int MAX_RECENT_RECIPE_TYPES = 6;
    private static boolean favoritesOnly;
    private static int typeCursorIndex;
    private static boolean typeKeyboardNavigation;
    private static boolean favoritesLoaded;
    private static boolean typeViewPreferencesLoaded;
    private static boolean hasSelectedRecipeType;
    private static final List<String> stagedRecipes = new ArrayList<>();
    private static final List<String> stagedRecipeIds = new ArrayList<>();
    private static final List<RecipeSnippetGenerator.Type> stagedRecipeTypes = new ArrayList<>();
    private static final List<String> stagedOriginalRecipeTypes = new ArrayList<>();
    private static final List<RecipeDependencyModel.Definition> stagedGraphDefinitions = new ArrayList<>();
    private static final List<RecipeEditorDraft> stagedEditorDrafts = new ArrayList<>();
    private static int editingStagedIndex = -1;
    private static RecipeEditorDraft pendingEditorDraft;
    private static int pendingEditorDraftEditingIndex = -1;
    private static String pendingEditorDraftBaseFragment = "";
    private static boolean editorDraftDirty;
    private static long editorDraftSaveAt;
    private static final long EDITOR_DRAFT_SAVE_DELAY_MS = 700L;
    private static RecipeStageStore.Entry lastRemovedStageEntry;
    private static int lastRemovedStageIndex = -1;
    private static RecipeSnippetGenerator.Type stagedCopyFilter;
    private static boolean stagedStateLoaded;
    private static boolean includeEventWrapper = true;
    private static boolean organizeStageOutput;
    private static final RecipeScriptInsertPanel scriptInsertPanel = new RecipeScriptInsertPanel();
    private static final CurrentRecipePanel currentRecipePanel = new CurrentRecipePanel();
    private static int stageScroll;
    private static int stageRemoveScroll;
    private static boolean stageScrollerDragging;
    private static boolean stageListScrollerDragging;
    private static int stageScrollerDragOffset;
    private static final int STAGE_SCROLLBAR_HANDLE_HEIGHT = 15;
    private static final int STAGE_SCROLLBAR_HIT_WIDTH = 13;
    private static int stageListCursor;
    private static boolean stageRemoveMode;
    private static String stageSearchQuery = "";
    private static boolean stageSearchFocused;
    private static EditBox stageSearchBox;
    private static String cachedStageSearchQuery;
    private static List<Integer> cachedStageSearchResults;
    private static String stageMessage =PlayerText.tr("本地自动保存已开启");
    private static List<String> cachedStageLines;
    private static Font cachedStageFont;
    private static String status = "";
    private static String scriptReloadToastText = "";
    private static long scriptReloadToastExpiresAt;
    private static boolean scriptReloadToastSuccess;
    private static int left;
    private static int top;
    private static int panelWidth = MIN_WIDTH;
    private static int panelHeight;
    private static int stageWidth = DEFAULT_STAGE_WIDTH;
    private static long lastStageDividerClickMillis;
    private static boolean stageDividerDragging;
    private static boolean ldlibStageSearch = true;
    private static boolean ldlibEditorDecorations;
    private static int ldlibFocusCount;
    private static int scaledMouseX;
    private static int scaledMouseY;
    private static int screenMouseX;
    private static int screenMouseY;
    private static int stageDividerDragOffset;
    private static float uiScale = 1.0F;
    private static boolean treeFullscreen;

    private RecipeCreatorOverlay() {
    }

    public static boolean isOpen() {
        return owner != null;
    }

    /** True when the open/close key should type into a field instead of toggling the editor. */
    public static boolean shouldIgnoreToggleKey() {
        if (!isOpen()) return false;
        var jei = JeiCopyPlugin.runtime();
        return idFocused || focusedEditorTextField() != null
                || timeFocused || loopsFocused || matterCannonWeightFocused
                || mekFieldFocused >= 0 || lycheeFieldFocused >= 0 || eidolonFieldFocused >= 0
                || ieFieldFocused >= 0 || stageSearchFocused || typeSearchFocused
                || (sequenceItemIdBox != null && sequenceItemIdBox.isFocused())
                || (sequenceItemNameBox != null && sequenceItemNameBox.isFocused())
                || currentRecipePanel.hasTextFocus() || scriptInsertPanel.hasTextFocus() || ldlibTextFocused()
                || (jei != null && jei.getIngredientListOverlay().hasKeyboardFocus());
    }

    public static IGuiProperties jeiProperties(RecipeCreatorScreen screen) {
        layout(screen);
        int screenWidth = screenWidth(screen);
        int screenHeight = screenHeight(screen);
        int guiLeft = Math.round(left * uiScale);
        int guiTop = Math.round(top * uiScale);
        int guiWidth = Math.min(Math.max(1, screenWidth - guiLeft), Math.max(1, Math.round(panelWidth * uiScale)));
        int guiHeight = Math.min(Math.max(1, screenHeight - guiTop), Math.max(1, Math.round(panelHeight * uiScale)));
        return new IGuiProperties() {
            @Override
            public Class<? extends Screen> screenClass() {
                return RecipeCreatorScreen.class;
            }

            @Override
            public int guiLeft() {
                return guiLeft;
            }

            @Override
            public int guiTop() {
                return guiTop;
            }

            @Override
            public int guiXSize() {
                return guiWidth;
            }

            @Override
            public int guiYSize() {
                return guiHeight;
            }

            @Override
            public int screenWidth() {
                return screenWidth;
            }

            @Override
            public int screenHeight() {
                return screenHeight;
            }
        };
    }

    public static void open(Screen screen, HoveredIngredient hovered) {
        if (screen == null) {
            return;
        }
        loadFavoriteRecipeTypes();
        loadRecipeTypeViewPreferences();
        restoreStagedState();
        owner = screen;
        setStageColumnWidth(UiScaleConfig.stageWidth());
        stageDividerDragging = false;
        lastStageDividerClickMillis = 0;
        treeFullscreen = false;
        stageRemoveMode = false;
        stageScrollerDragging = false;
        stageListScrollerDragging = false;
        clearStageSearchFocus();
        editingStagedIndex = -1;
        disableOldRecipe = false;
        selectingOldRecipe = false;
        jeiRecipeSelectionAction = JeiRecipeSelectionAction.NONE;
        jeiSelectionScreenSeen = false;
        oldRecipeSelectionPrompt = "";
        oldRecipeTargetSlot = -1;
        oldRecipeTargetItemId = "";
        oldRecipeIdsToRemove.clear();
        clearMultiSlotSelection();
        scriptInsertPanel.close();
        currentRecipePanel.close();
        cachedStageLines = null;
        page = Page.TYPE_SELECT;
        type = RecipeSnippetGenerator.Type.SHAPED;
        typeScroll = 0;
        typeCursorIndex = 0;
        typeKeyboardNavigation = false;
        typeScrollbarDragging = false;
        typeSearch = "";
        if (typeSearchBox != null) typeSearchBox.setValue("");
        clearTypeSearchFocus();
        hasSelectedRecipeType = false;
        Arrays.fill(inputs, null);
        Arrays.fill(outputs, null);
        Arrays.fill(outputChances, 1.0);
        Arrays.fill(miInputChances, 1.0);
        assemblySteps.clear();
        assemblyStepScroll = 0;
        heatLevel = 0;
        if (hovered != null && !hovered.isFluid() && !hovered.itemStack().isEmpty()) {
            outputs[0] = HoveredIngredient.item(hovered.itemStack());
        }
        recipeId = "";
        if (recipeIdBox != null) recipeIdBox.setValue("");
        clearRecipeIdFocus();
        cookingTime = "200";
        assemblyLoops = "5";
        matterCannonWeight = "1.0";
        resetMekFields();
        resetLycheeFields();
        resetEidolonFields();
        resetIeFields();
        if (AdditionalRecipeCompatibility.supports(type)) AdditionalRecipeCompatibility.reset(type, ieFields, mekFields);
        clearRecipeInputFocus();
        pickingOutput = -1;
        pickingInput = -1;
        clearMultiSlotSelection();
        clearInputTagPicker();
        registeringSequenceItem = false;
        choosingSequenceDefaultItem = false;
        clearSequenceItemRegistrationFocus();
        pickingAssemblyStep = -1;
        pickingLycheePredicate = -1;
        status = tr("editor.status.choose_type");
        if (pendingEditorDraft != null) {
            int draftIndex = findPendingDraftIndex();
            RegistryAccess registryAccess = currentRegistryAccess();
            if (registryAccess != null && applyEditorDraft(pendingEditorDraft, registryAccess, false, draftIndex)) {
                if (hovered != null && outputs[0] == null && !hovered.isFluid() && !hovered.itemStack().isEmpty()) {
                    outputs[0] = HoveredIngredient.item(hovered.itemStack());
                    markEditorDraftDirty();
                }
                status = tr("editor.status.draft_restored");
                stageMessage = tr("editor.status.draft_restored_stage");
            }
        }
        layout(screen);
    }

    public static void close() {
        Screen previousOwner = owner;
        if (editorDraftDirty) saveStagedState();
        UiScaleConfig.setStageWidth(stageWidth);
        stageDividerDragging = false;
        lastStageDividerClickMillis = 0;
        scriptInsertPanel.close();
        currentRecipePanel.close();
        treeFullscreen = false;
        stageRemoveMode = false;
        clearStageSearchFocus();
        selectingOldRecipe = false;
        jeiRecipeSelectionAction = JeiRecipeSelectionAction.NONE;
        jeiSelectionScreenSeen = false;
        oldRecipeSelectionPrompt = "";
        clearTypeSearchFocus();
        typeScrollbarDragging = false;
        stageScrollerDragging = false;
        stageListScrollerDragging = false;
        owner = null;
        clearRecipeInputFocus();
        pickingOutput = -1;
        pickingInput = -1;
        clearMultiSlotSelection();
        pickingAssemblyStep = -1;
        pickingLycheePredicate = -1;
        registeringSequenceItem = false;
        choosingSequenceDefaultItem = false;
        clearSequenceItemRegistrationFocus();
        status = "";
        if (previousOwner instanceof RecipeCreatorScreen creator
                && Minecraft.getInstance().screen == creator) {
            Minecraft.getInstance().setScreen(creator.parentScreen());
        }
        workshopChrome.release();
        workshopScreenOverlays.release();
    }

    public static void tick() {
        if (isOpen() && editorDraftDirty && Util.getMillis() >= editorDraftSaveAt) {
            saveStagedState();
        }
    }

    public static void render(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!isOpen()) {
            return;
        }
        if (screen != owner) {
            if (selectingInputTag) {
                workshopScreenOverlays.renderTagPicker(screen, graphics, mouseX, mouseY, partialTick);
                return;
            }
            if (isJeiRecipeScreen(screen)) {
                jeiSelectionScreenSeen = selectingOldRecipe
                        || jeiRecipeSelectionAction != JeiRecipeSelectionAction.NONE;
                if (jeiSelectionScreenSeen) workshopScreenOverlays.renderJeiHint(screen, graphics, mouseX, mouseY, partialTick);
                return;
            }
            if (selectingOldRecipe || jeiRecipeSelectionAction != JeiRecipeSelectionAction.NONE) return;
            if (screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen) {
                owner = screen;
            } else {
                close();
                return;
            }
        }
        if (jeiSelectionScreenSeen && (selectingOldRecipe
                || jeiRecipeSelectionAction != JeiRecipeSelectionAction.NONE)
                && !isJeiRecipeScreen(screen)) {
            selectingOldRecipe = false;
            jeiRecipeSelectionAction = JeiRecipeSelectionAction.NONE;
            jeiSelectionScreenSeen = false;
            oldRecipeSelectionPrompt = "";
            status =PlayerText.tr("已退出 JEI 配方选择。");
        }

        layout(screen);
        Font font = Minecraft.getInstance().font;
        screenMouseX = mouseX;
        screenMouseY = mouseY;
        if (currentRecipePanel.isOpen() && treeFullscreen) {
            currentRecipePanel.setStagedRecipes(recipeTreeStagedEntries());
            workshopScreenOverlays.renderTreeFullscreen(screen, graphics, mouseX, mouseY, partialTick);
            return;
        }
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(0.0F, 0.0F, 5000.0F);
        pose.scale(uiScale, uiScale, 1.0F);

        scaledMouseX = (int) (mouseX / uiScale);
        scaledMouseY = (int) (mouseY / uiScale);
        workshopChrome.render(graphics, mouseX, mouseY, partialTick,
                Math.max(1, Math.round(screenWidth(screen) / uiScale)),
                Math.max(1, Math.round(screenHeight(screen) / uiScale)),
                panelWidth, panelHeight);
        // Staging is drawn by WorkshopModularChrome via LDLib2 widgets.
        PoseStack editorPose = graphics.pose();
        editorPose.pushPose();
        editorPose.translate(editorLeft() - left, 0, 0);
        int editorMouseX = scaledMouseX - (editorLeft() - left);
        if (currentRecipePanel.isOpen()) {
            // Recipe tree is drawn by WorkshopModularChrome via LDLib2 widgets.
        } else if (scriptInsertPanel.isOpen()) {
            // Script insert is drawn by WorkshopModularChrome via LDLib2 widgets.
        } else if (page == Page.TYPE_SELECT) {
            // Type list is drawn by WorkshopModularChrome via LDLib2 widgets.
        } else {
            // Editor form is drawn by WorkshopModularChrome via LDLib2 widgets.
        }
        editorPose.popPose();
        // Reload toast and sequence dialogs are drawn by WorkshopModularChrome via LDLib2 widgets.
        pose.popPose();
        if (selectingInputTag) workshopScreenOverlays.renderTagPicker(screen, graphics, mouseX, mouseY, partialTick);
    }

    public static void reportScriptReloadResult(String message, boolean success) {
        status = message;
        stageMessage =success ? PlayerText.tr("脚本与配方重载成功 · 无报错") : PlayerText.tr("脚本重载完成，请查看错误提示");
        scriptReloadToastText = message;
        scriptReloadToastSuccess = success;
        scriptReloadToastExpiresAt = System.currentTimeMillis() + 5000L;
    }

    private static void drawScriptReloadToast(GuiGraphics graphics, Font font) {
        if (scriptReloadToastText.isEmpty() || System.currentTimeMillis() >= scriptReloadToastExpiresAt) return;
        int toastWidth = Math.min(panelWidth - 24, Math.max(220, font.width(scriptReloadToastText) + 28));
        int x = left + (panelWidth - toastWidth) / 2;
        int y = top + 48;
        int accent = scriptReloadToastSuccess ? 0xFF3A8B5A : 0xFFB64B4B;
        LdlibUiStyle.drawPanelBackground(graphics, x, y, toastWidth, 31);
        graphics.fill(x + 5, y + 5, x + 8, y + 26, accent);
        String label = font.width(scriptReloadToastText) > toastWidth - 24
                ? font.plainSubstrByWidth(scriptReloadToastText, toastWidth - 38) + "…" : scriptReloadToastText;
        drawCentered(font, graphics, label, x + 12, y + 10, toastWidth - 18,
                scriptReloadToastSuccess ? 0xFF286B43 : 0xFF8E2E2E);
    }

    private static void drawWindowTooltips(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (inside(mouseX, mouseY, headerZoomOutX(), top + 8, ZOOM_BUTTON_WIDTH, HEADER_BUTTON_HEIGHT)) {
            LdlibUiStyle.drawTooltip(graphics, font, Component.translatable("screen.kubejs_hand_copy.ui.scale_down",
                    Math.round(effectiveZoom() * 100) + "%"), mouseX, mouseY, left, top, panelWidth, panelHeight);
        } else if (inside(mouseX, mouseY, headerZoomInX(), top + 8, ZOOM_BUTTON_WIDTH, HEADER_BUTTON_HEIGHT)) {
            LdlibUiStyle.drawTooltip(graphics, font, Component.translatable("screen.kubejs_hand_copy.ui.scale_up",
                    Math.round(effectiveZoom() * 100) + "%"), mouseX, mouseY, left, top, panelWidth, panelHeight);
        } else if (inside(mouseX, mouseY, headerZoomResetX(), top + 8, ZOOM_RESET_WIDTH, HEADER_BUTTON_HEIGHT)) {
            LdlibUiStyle.drawTooltip(graphics, font, Component.translatable("screen.kubejs_hand_copy.ui.scale_reset"),
                    mouseX, mouseY, left, top, panelWidth, panelHeight);
        } else if (currentRecipePanel.isOpen()
                && inside(mouseX, mouseY, treeFullscreenButtonX(), top + 8, treeFullscreenButtonWidth(), HEADER_BUTTON_HEIGHT)) {
            LdlibUiStyle.drawTooltip(graphics, font, Component.translatable("screen.kubejs_hand_copy.recipe_tree.fullscreen"),
                    mouseX, mouseY, editorLeft(), top, formWidth(), panelHeight);
        } else if (showMbd2Button() && inside(mouseX, mouseY, left + 106, top + 8, 76, HEADER_BUTTON_HEIGHT)) {
            LdlibUiStyle.drawTooltip(graphics, font, Component.translatable("screen.kubejs_hand_copy.header.mbd2_tooltip"),
                    mouseX, mouseY, left, top, panelWidth, panelHeight);
        } else if (inside(mouseX, mouseY, headerCloseX(), top + 8, CLOSE_BUTTON_WIDTH, HEADER_BUTTON_HEIGHT)) {
            String shortcut = ClientKeyRegistration.OPEN_RECIPE_CREATOR.getTranslatedKeyMessage().getString();
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.translatable("screen.kubejs_hand_copy.header.close_tooltip", shortcut),
                    mouseX, mouseY, left, top, panelWidth, panelHeight);
        }
    }

    private static void drawWindow(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        drawPanelTexture(graphics, left, top, panelWidth, panelHeight);
        drawSeparator(graphics, left + 8, top + 40, panelWidth - 16);
        drawButton(graphics, font, headerCloseX(), top + 8, CLOSE_BUTTON_WIDTH, HEADER_BUTTON_HEIGHT,
                "×", mouseX, mouseY, false);

        drawButton(graphics, font, left + 12, top + 8, 86, HEADER_BUTTON_HEIGHT,
                tr("header.recipe_tree"), mouseX, mouseY, currentRecipePanel.isOpen());
        boolean showBack = currentRecipePanel.isOpen() || scriptInsertPanel.isOpen() || page != Page.TYPE_SELECT;
        if (showBack) drawButton(graphics, font, left + 106, top + 8, 76, HEADER_BUTTON_HEIGHT,
                currentRecipePanel.isOpen() || scriptInsertPanel.isOpen() ? tr("header.back") : tr("header.types"), mouseX, mouseY, false);
        if (showMbd2Button()) drawButton(graphics, font, left + 106, top + 8, 76, HEADER_BUTTON_HEIGHT,
                "MBD2", mouseX, mouseY, false);
        if (page == Page.EDIT && !currentRecipePanel.isOpen() && !scriptInsertPanel.isOpen()) {
            drawButton(graphics, font, headerClearButtonX(), top + 8, CLEAR_BUTTON_WIDTH, HEADER_BUTTON_HEIGHT,
                    tr("header.clear"), mouseX, mouseY, false);
        }
        String title = currentRecipePanel.isOpen() ? tr("header.title.tree")
                : scriptInsertPanel.isOpen() ? tr("header.title.insert")
                : page == Page.TYPE_SELECT ? tr("header.title.types") : type.label();
        int titleX = STAGE_ON_LEFT ? editorLeft() + 10 : left + (showBack ? 190 : 106);
        int titleRight = headerZoomOutX() - 8;
        int titleWidth = Math.max(0, titleRight - titleX);
        drawCentered(font, graphics, clipped(font, title, Math.max(1, titleWidth - 8)), titleX, top + 17,
                titleWidth, COLOR_TEXT);
        if (currentRecipePanel.isOpen()) {
            drawButton(graphics, font, treeFullscreenButtonX(), top + 8, treeFullscreenButtonWidth(), HEADER_BUTTON_HEIGHT,
                    tr("header.fullscreen_canvas"), mouseX, mouseY, treeFullscreen);
        }
        String zoomPercent = Math.round(effectiveZoom() * 100) + "%";
        drawButton(graphics, font, headerZoomOutX(), top + 8, ZOOM_BUTTON_WIDTH, HEADER_BUTTON_HEIGHT,
                "−", mouseX, mouseY, false);
        drawButton(graphics, font, headerZoomResetX(), top + 8, ZOOM_RESET_WIDTH, HEADER_BUTTON_HEIGHT,
                zoomPercent, mouseX, mouseY, false);
        drawButton(graphics, font, headerZoomInX(), top + 8, ZOOM_BUTTON_WIDTH, HEADER_BUTTON_HEIGHT,
                "+", mouseX, mouseY, false);
    }

    private static void drawTypeSelect(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        graphics.drawString(font, tr("type.search"), left + 16, top + 49, COLOR_TEXT, false);
        int searchWidth = typeSearchWidth();
        int searchX = typeSearchX();
        int searchY = top + 44;
        ensureTypeSearch(font);
        positionTypeSearch(searchX, searchY, searchWidth);
        LdlibUiStyle.drawTextFieldBackground(graphics, searchX, searchY,
                searchWidth, 20, typeSearchBox.isFocused());
        typeSearchBox.render(graphics, mouseX, mouseY, 0.0F);
        typeSearchFocused = typeSearchBox.isFocused();
        drawButton(graphics, font, typeFavoritesButtonX(), top + 44, 62, 20,
                favoritesOnly ? tr("type.favorites_on") : tr("type.favorites"), mouseX, mouseY, favoritesOnly);
        boolean allVisibleGroupsCollapsed = areAllVisibleTypeGroupsCollapsed();
        drawButton(graphics, font, typeGroupToggleButtonX(), top + 44, 48, 20,
                allVisibleGroupsCollapsed ? tr("type.expand") : tr("type.collapse"), mouseX, mouseY, false);
        if (inside(mouseX, mouseY, typeGroupToggleButtonX(), top + 44, 48, 20)) {
            LdlibUiStyle.drawTooltip(graphics, font, Component.literal(allVisibleGroupsCollapsed
                    ? tr("type.expand_all_tooltip") : tr("type.collapse_all_tooltip")), mouseX, mouseY,
                    left, top, formWidth(), panelHeight);
        }
        drawButton(graphics, font, left + formWidth() - 58, top + 44, 42, 20,
                tr("type.clear"), mouseX, mouseY, false);
        int listTop = top + TYPE_LIST_TOP;
        int listBottom = top + panelHeight - TYPE_LIST_BOTTOM_MARGIN;
        int listX = left + 14;
        int listWidth = formWidth() - 28;
        int cardWidth = typeCardWidth();
        List<TypeGroupLayout> groups = typeGroupLayouts();
        List<RecipeSnippetGenerator.Type> visibleTypes = typeListTypes(groups);
        typeCursorIndex = visibleTypes.isEmpty() ? 0
                : Mth.clamp(typeCursorIndex, 0, visibleTypes.size() - 1);
        RecipeSnippetGenerator.Type cursorType = visibleTypes.isEmpty() ? null : visibleTypes.get(typeCursorIndex);
        long matchingTypeCount = groups.stream().flatMap(group -> group.matchingTypes().stream()).distinct().count();

        for (TypeGroupLayout group : groups) {
            int headerY = listTop + group.headerOffset() - typeScroll;
            if (headerY >= listTop && headerY + TYPE_GROUP_HEADER_HEIGHT <= listBottom) {
                boolean collapsed = collapsedTypeGroups.contains(group.key());
                graphics.fill(listX, headerY + 3, listX + 3, headerY + 14, COLOR_ACCENT);
                String count = Integer.toString(group.matchingTypes().size());
                int countX = listX + listWidth - 39 - font.width(count);
                graphics.drawString(font, clipped(font, typeGroupTitle(group.key()), countX - listX - 18),
                        listX + 9, headerY + 4, COLOR_TEXT, false);
                graphics.drawString(font, count, countX, headerY + 4, COLOR_SECONDARY, false);
                graphics.fill(listX, headerY + 15, listX + listWidth - 34, headerY + 16, COLOR_SHADOW);
                graphics.fill(listX, headerY + 16, listX + listWidth - 34, headerY + 17, COLOR_GRID_LINE);
                drawButton(graphics, font, listX + listWidth - 29, headerY + 1, 18, 16,
                        collapsed ? "+" : "−", mouseX, mouseY, false);
                if (inside(mouseX, mouseY, listX + listWidth - 29, headerY + 1, 18, 16)) {
                    LdlibUiStyle.drawTooltip(graphics, font,
                            Component.literal(collapsed ? tr("type.expand_group") : tr("type.collapse_group")), mouseX, mouseY,
                            left, top, formWidth(), panelHeight);
                }
            }
            for (TypeCardRow row : group.rows()) {
                int cardY = listTop + row.topOffset() - typeScroll;
                if (cardY < listTop || cardY + TYPE_CARD_HEIGHT > listBottom) continue;
                drawTypeCard(graphics, font, mouseX, mouseY, row.first(), listX, cardY, cardWidth,
                        typeKeyboardNavigation && row.first() == cursorType);
                if (row.second() != null) {
                    drawTypeCard(graphics, font, mouseX, mouseY, row.second(),
                            listX + cardWidth + 8, cardY, cardWidth,
                            typeKeyboardNavigation && row.second() == cursorType);
                }
            }
        }

        if (groups.isEmpty()) {
            graphics.drawString(font, favoritesOnly ? tr("type.empty_favorites") : tr("type.empty_search"),
                    listX + 4, listTop + 10, COLOR_SECONDARY, false);
        }

        int maxScroll = maxTypeScroll();
        drawTypeScrollbar(graphics, listTop, listBottom, listX + listWidth - TYPE_SCROLLBAR_WIDTH, maxScroll);
        String countText = tr("type.count", groups.size(), matchingTypeCount);
        int countX = left + formWidth() - 16 - font.width(countText);
        String helpText = visibleTypes.isEmpty() && matchingTypeCount > 0
                ? tr("type.help_collapsed")
                : tr("type.help");
        graphics.drawString(font, clipped(font, helpText, Math.max(0, countX - (left + 16) - 12)),
                left + 16, top + panelHeight - 31, COLOR_SECONDARY, false);
        graphics.drawString(font, countText, countX,
                top + panelHeight - 31, COLOR_SECONDARY, false);
        drawSeparator(graphics, left + 14, top + panelHeight - 42, formWidth() - 28);
    }

    private static void drawTypeCard(GuiGraphics graphics, Font font, int mouseX, int mouseY,
                                     RecipeSnippetGenerator.Type type, int x, int y, int width,
                                     boolean keyboardSelected) {
        boolean hovered = inside(mouseX, mouseY, x, y, width, TYPE_CARD_HEIGHT);
        LdlibUiStyle.drawFlatPanel(graphics, x, y, width, TYPE_CARD_HEIGHT);
        graphics.fill(x + 3, y + 3, x + width - 3, y + TYPE_CARD_HEIGHT - 3,
                hovered || keyboardSelected ? 0xFF3A3A3A : 0xFF2A2A2A);
        if (hovered || keyboardSelected) graphics.fill(x + 3, y + 4, x + 5, y + TYPE_CARD_HEIGHT - 4, COLOR_ACCENT);
        if (keyboardSelected) graphics.renderOutline(x + 1, y + 1, width - 2, TYPE_CARD_HEIGHT - 2, COLOR_ACCENT);
        boolean favorite = favoriteRecipeTypes.contains(type);
        int starX = x + width - 23;
        boolean starHovered = inside(mouseX, mouseY, starX, y + 4, 18, 20);
        if (starHovered) graphics.fill(starX, y + 4, starX + 18, y + 24, COLOR_ACTIVE);
        drawCentered(font, graphics, favorite ? "★" : "☆", starX, y + 9, 18,
                favorite ? COLOR_ACCENT : COLOR_SECONDARY);
        graphics.drawString(font, clipped(font, type.label(), width - 40), x + 10, y + 10, COLOR_TEXT, false);
        if (starHovered) {
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.literal(favorite ? tr("type.unfavorite") : tr("type.favorite")), mouseX, mouseY,
                    left, top, formWidth(), panelHeight);
        } else if (hovered) {
            LdlibUiStyle.drawTooltip(graphics, font, Component.literal(type.label() + " · "
                    + typeGroupTitle(typeGroupKey(type))), mouseX, mouseY, left, top, formWidth(), panelHeight);
        }
    }

    private static void drawStage(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        int x = stageLeft();
        int dividerX = dividerX();
        graphics.fill(dividerX, top + 42, dividerX + 1, top + panelHeight - 2, COLOR_SHADOW);
        boolean dividerHovered = inside(mouseX, mouseY, dividerX - 4, top + 42, 8, panelHeight - 44);
        int gripY = top + panelHeight / 2;
        int gripX = dividerX - 3;
        LdlibUiStyle.drawSmallScroller(graphics, gripX, gripY - 7, true);
        if (stageDividerDragging || inside(mouseX, mouseY, gripX - 2, gripY - 9, 11, 19)) {
            graphics.renderOutline(gripX - 1, gripY - 8, 9, 17, COLOR_ACTIVE);
        }
        if (dividerHovered) {
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.translatable("screen.kubejs_hand_copy.stage.resize_tooltip"), mouseX, mouseY,
                    stageLeft(), top, stageWidth(), panelHeight);
        }
        graphics.drawString(font, clipped(font, tr("stage.count", stagedRecipes.size(), stageMessage),
                stageWidth() - 20), x + 10, top + 49, COLOR_SECONDARY, false);
        drawButton(graphics, font, x + 10, top + 65, stageWidth() - 20, 22,
                includeEventWrapper ? tr("stage.wrapper_on") : tr("stage.wrapper_off"), mouseX, mouseY, false);
        String filter = stagedCopyFilter == null ? tr("stage.filter_all") : clipped(font, stagedCopyFilter.label(), stageWidth() - 78);
        drawButton(graphics, font, x + 10, top + 92, stageWidth() - 20, 22,
                tr("stage.filter", filter), mouseX, mouseY, false);
        if (inside(mouseX, mouseY, x + 10, top + 92, stageWidth() - 20, 22)) {
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.translatable("screen.kubejs_hand_copy.stage.filter_tooltip"),
                    mouseX, mouseY, stageLeft(), top, stageWidth(), panelHeight);
        }
        if (!scriptInsertPanel.isOpen()) {
            drawButton(graphics, font, stageActionX(0), top + 119, stageActionWidth(), 22,
                    Component.translatable("screen.kubejs_hand_copy.stage.open_recipe_file").getString(),
                    mouseX, mouseY, false);
            drawButton(graphics, font, stageActionX(1), top + 119, stageActionWidth(), 22,
                    Component.translatable("screen.kubejs_hand_copy.stage.insert_recipe_file").getString(),
                    mouseX, mouseY, true);
            drawButton(graphics, font, stageActionX(2), top + 119, stageActionWidth(), 22,
                    tr("stage.reload"), mouseX, mouseY, false);
        }

        int previewTop = stagePreviewTop();
        int previewBottom = stagePreviewBottom();
        LdlibUiStyle.drawTextAreaBackground(graphics, x + 9, previewTop, stageWidth() - 18,
                previewBottom - previewTop, false);
        if (stageRemoveMode) drawStageRecipeList(graphics, font, x, previewTop, previewBottom, mouseX, mouseY);
        else drawStageCode(graphics, font, x, previewTop, previewBottom);
        drawButton(graphics, font, stageFooterActionX(0), top + panelHeight - 70, stageFooterActionWidth(), 22,
                stagedCopyFilter == null ? tr("stage.copy_all") : tr("stage.copy_type"), mouseX, mouseY, true);
        drawButton(graphics, font, stageFooterActionX(1), top + panelHeight - 70, stageFooterActionWidth(), 22,
                organizeStageOutput ? tr("stage.organize_on") : tr("stage.organize"), mouseX, mouseY, organizeStageOutput);
        if (inside(mouseX, mouseY, stageFooterActionX(0), top + panelHeight - 70, stageFooterActionWidth(), 22)) {
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.translatable("screen.kubejs_hand_copy.stage.copy_tooltip"), mouseX, mouseY,
                    stageLeft(), top, stageWidth(), panelHeight);
        } else if (inside(mouseX, mouseY, stageFooterActionX(1), top + panelHeight - 70, stageFooterActionWidth(), 22)) {
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.translatable("screen.kubejs_hand_copy.stage.organize_tooltip"), mouseX, mouseY,
                    stageLeft(), top, stageWidth(), panelHeight);
        }
        drawButton(graphics, font, stageActionX(0), top + panelHeight - 42, stageActionWidth(), 22,
                lastRemovedStageEntry == null ? tr("stage.undo") : tr("stage.restore_deleted"), mouseX, mouseY, false);
        drawButton(graphics, font, stageActionX(1), top + panelHeight - 42, stageActionWidth(), 22,
                tr("stage.manage"), mouseX, mouseY, stageRemoveMode);
        drawButton(graphics, font, stageActionX(2), top + panelHeight - 42, stageActionWidth(), 22,
                tr("stage.clear"), mouseX, mouseY, false);
        if (inside(mouseX, mouseY, stageActionX(0), top + panelHeight - 42, stageActionWidth(), 22)) {
            LdlibUiStyle.drawTooltip(graphics, font, Component.literal(lastRemovedStageEntry == null
                    ? tr("stage.undo_tooltip") : tr("stage.restore_tooltip")), mouseX, mouseY,
                    stageLeft(), top, stageWidth(), panelHeight);
        } else if (inside(mouseX, mouseY, stageActionX(1), top + panelHeight - 42,
                stageActionWidth(), 22)) {
            LdlibUiStyle.drawTooltip(graphics, font, Component.literal(stageRemoveMode
                    ? tr("stage.manage_open_tooltip")
                    : tr("stage.manage_tooltip")), mouseX, mouseY,
                    stageLeft(), top, stageWidth(), panelHeight);
        } else if (!scriptInsertPanel.isOpen()
                && inside(mouseX, mouseY, stageActionX(2), top + 119, stageActionWidth(), 22)) {
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.translatable("screen.kubejs_hand_copy.stage.reload_tooltip"),
                    mouseX, mouseY, stageLeft(), top, stageWidth(), panelHeight);
        }
    }

    private static void drawStageCode(GuiGraphics graphics, Font font, int x, int previewTop, int previewBottom) {
        if (stagedRecipes.isEmpty()) {
            int centerY = (previewTop + previewBottom) / 2;
            int hintWidth = stageEmptyHintWidth(stageWidth());
            List<String> emptyLines = new ArrayList<>();
            emptyLines.add(tr("stage.empty"));
            emptyLines.addAll(WorkshopWidgets.wrappedKeepingAmpersand(font, tr("stage.empty_hint1"), hintWidth));
            emptyLines.addAll(WorkshopWidgets.wrappedKeepingAmpersand(font, tr("stage.empty_hint2"), hintWidth));
            int lineY = centerY - (emptyLines.size() * 11) / 2;
            for (int i = 0; i < emptyLines.size(); i++) {
                int color = i == 0 ? COLOR_TEXT : WorkshopWidgets.HINT_ON_DARK;
                drawCentered(font, graphics, emptyLines.get(i), x + 16, lineY + i * 11, hintWidth, color);
            }
            return;
        }
        List<String> lines = stagePreviewLines(font);
        int visible = stageVisibleLines();
        stageScroll = Mth.clamp(stageScroll, 0, Math.max(0, lines.size() - visible));
        int last = Math.min(lines.size(), stageScroll + visible);
        for (int index = stageScroll; index < last; index++) {
            graphics.drawString(font, lines.get(index), x + 14, previewTop + 4 + (index - stageScroll) * 11,
                    COLOR_TEXT, false);
        }
        drawStageScrollbar(graphics, previewTop + 4, previewBottom - 4,
                lines.size() - visible, stageScroll);
        if (lines.size() > visible) {
            String position = tr("stage.scroll_position", stageScroll + 1, last, lines.size());
            graphics.drawString(font, clipped(font, position, stageWidth() - 20), x + 10, previewBottom + 3,
                    COLOR_SECONDARY, false);
        }
    }

    private static void drawStageRecipeList(GuiGraphics graphics, Font font, int x, int previewTop,
                                            int previewBottom, int mouseX, int mouseY) {
        int searchX = x + 11;
        int searchY = previewTop + 2;
        int searchWidth = stageWidth() - 22;
        if (!ldlibStageSearch) {
            ensureStageSearch(font);
            LdlibUiStyle.positionTextField(stageSearchBox, searchX, searchY, searchWidth, 18);
            LdlibUiStyle.drawTextFieldBackground(graphics, searchX, searchY,
                    searchWidth, 18, stageSearchBox.isFocused());
            stageSearchBox.render(graphics, mouseX, mouseY, 0.0F);
            stageSearchFocused = stageSearchBox.isFocused();
        }
        int listTop = stageListTop();
        int rowHeight = 22;
        int visibleRows = Math.max(1, (previewBottom - listTop) / rowHeight);
        List<Integer> matches = filteredStageIndices();
        stageRemoveScroll = Mth.clamp(stageRemoveScroll, 0, Math.max(0, matches.size() - visibleRows));
        keepStageListCursorVisible(matches.size(), visibleRows);
        if (stagedRecipes.isEmpty()) {
            graphics.drawString(font, tr("stage.list_empty"), x + 14, listTop + 5, COLOR_SECONDARY, false);
            drawStageScrollbar(graphics, listTop, previewBottom - 2, 0, 0);
            return;
        }
        if (matches.isEmpty()) {
            graphics.drawString(font, tr("stage.list_no_matches"), x + 14, listTop + 5, COLOR_SECONDARY, false);
            drawStageScrollbar(graphics, listTop, previewBottom - 2, 0, 0);
            return;
        }
        int last = Math.min(matches.size(), stageRemoveScroll + visibleRows);
        int hoveredIndex = -1;
        for (int row = 0; row < last - stageRemoveScroll; row++) {
            int matchIndex = stageRemoveScroll + row;
            int index = matches.get(matchIndex);
            int rowY = listTop + row * rowHeight;
            int rowX = x + 11;
            int rowWidth = stageWidth() - 34;
            boolean hovered = inside(mouseX, mouseY, rowX, rowY, rowWidth, rowHeight - 2);
            if (hovered) hoveredIndex = index;
            LdlibUiStyle.drawButtonBackground(graphics, rowX, rowY, rowWidth, rowHeight - 2,
                    hovered || matchIndex == stageListCursor);
            String label = stagedRecipeSummary(index);
            int upX = stageRowUpX(rowX, rowWidth);
            int downX = stageRowDownX(rowX, rowWidth);
            int restoreX = stageRowRestoreX(rowX, rowWidth);
            int copyX = stageRowCopyX(rowX, rowWidth);
            int deleteX = stageRowDeleteX(rowX, rowWidth);
            boolean canRestore = canRestoreStagedRecipe(index);
            LdlibUiStyle.drawButtonLabel(graphics, font, label, rowX + 4, rowY,
                    rowWidth - 134, rowHeight - 2, hovered || matchIndex == stageListCursor, true, false);
            drawButton(graphics, font, upX, rowY + 1, 16, 18, "↑", mouseX, mouseY, index > 0);
            drawButton(graphics, font, downX, rowY + 1, 16, 18, "↓", mouseX, mouseY,
                    index + 1 < stagedRecipes.size());
            drawButton(graphics, font, restoreX, rowY + 1, 26, 18,
                    canRestore ? PlayerText.tr("还") : "—", mouseX, mouseY, canRestore);
            drawButton(graphics, font, copyX, rowY + 1, 34, 18, tr("stage.copy"), mouseX, mouseY, false);
            drawButton(graphics, font, deleteX, rowY + 1, 16, 18, "×", mouseX, mouseY, false);
        }
        if (hoveredIndex >= 0) {
            int row = matches.indexOf(hoveredIndex) - stageRemoveScroll;
            int rowX = x + 11;
            int rowWidth = stageWidth() - 34;
            int upX = stageRowUpX(rowX, rowWidth);
            int downX = stageRowDownX(rowX, rowWidth);
            int restoreX = stageRowRestoreX(rowX, rowWidth);
            int restoreY = listTop + row * rowHeight + 1;
            String tooltip = inside(mouseX, mouseY, upX, restoreY, 16, 18)
                    ? hoveredIndex > 0 ? tr("stage.move_up") : tr("stage.already_first")
                    : inside(mouseX, mouseY, downX, restoreY, 16, 18)
                    ? hoveredIndex + 1 < stagedRecipes.size() ? tr("stage.move_down") : tr("stage.already_last")
                    : inside(mouseX, mouseY, restoreX, restoreY, 26, 18)
                    ? canRestoreStagedRecipe(hoveredIndex)
                    ? tr("stage.restore_editor") : stagedRecipeTypes.get(hoveredIndex) == RecipeSnippetGenerator.Type.EXISTING
                    ? tr("stage.restore_existing_unsupported")
                    : tr("stage.restore_missing")
                    : stagedRecipeSummary(hoveredIndex);
            LdlibUiStyle.drawTooltip(graphics, font, Component.literal(tooltip), mouseX, mouseY,
                    stageLeft(), top, stageWidth(), panelHeight);
        }
        drawStageScrollbar(graphics, listTop, previewBottom - 2, matches.size() - visibleRows, stageRemoveScroll);
        graphics.drawString(font, tr("stage.reorder_hint"), x + 10, previewBottom + 3, COLOR_SECONDARY, false);
        if (matches.size() > visibleRows || matches.size() != stagedRecipes.size()) {
            String page = (stageRemoveScroll + 1) + "–" + last + " / " + matches.size()
                    + (matches.size() == stagedRecipes.size() ? "" : PlayerText.tr(" · 共 ") + stagedRecipes.size());
            int pageX = Math.max(x + 94, x + stageWidth() - 10 - font.width(page));
            graphics.drawString(font, page, pageX, previewBottom + 3, COLOR_SECONDARY, false);
        }
    }

    private static void ensureStageSearch(Font font) {
        if (stageSearchBox != null) return;
        stageSearchBox = new EditBox(font, 0, 0, 100, 18, Component.literal(PlayerText.tr("搜索暂存配方")));
        stageSearchBox.setMaxLength(120);
        stageSearchBox.setBordered(false);
        stageSearchBox.setTextColor(LdlibUiStyle.TEXT_FIELD_TEXT);
        stageSearchBox.setTextShadow(false);
        stageSearchBox.setValue(stageSearchQuery);
        stageSearchBox.setHint(LdlibUiStyle.textFieldHint(tr("stage.search_hint")));
        stageSearchBox.setResponder(value -> {
            stageSearchQuery = value;
            stageRemoveScroll = 0;
            stageListCursor = 0;
            invalidateStageSearchResults();
        });
    }

    private static void ensureTypeSearch(Font font) {
        if (typeSearchBox != null) return;
        typeSearchBox = new EditBox(font, 0, 0, 100, 12, Component.literal(PlayerText.tr("搜索配方类型")));
        typeSearchBox.setMaxLength(80);
        typeSearchBox.setBordered(false);
        typeSearchBox.setTextColor(LdlibUiStyle.TEXT_FIELD_TEXT);
        typeSearchBox.setTextShadow(false);
        typeSearchBox.setValue(typeSearch);
        typeSearchBox.setHint(LdlibUiStyle.textFieldHint(tr("type.search_hint")));
        typeSearchBox.setResponder(value -> {
            if (!typeSearch.equals(value)) {
                typeScroll = 0;
                typeCursorIndex = 0;
                typeKeyboardNavigation = false;
                collapsedTypeGroups.clear();
            }
            typeSearch = value;
        });
    }

    private static void positionTypeSearch(int x, int y, int width) {
        LdlibUiStyle.positionTextField(typeSearchBox, x, y, width, 20);
    }

    static int typeSearchX() {
        return left + 51;
    }

    static int typeSearchWidth() {
        return Math.max(80, formWidth() - 237);
    }

    static int typeFavoritesButtonX() {
        return left + formWidth() - 180;
    }

    static int typeGroupToggleButtonX() {
        return left + formWidth() - 112;
    }

    static boolean areAllVisibleTypeGroupsCollapsed() {
        List<TypeGroupLayout> groups = typeGroupLayouts();
        return !groups.isEmpty() && groups.stream().allMatch(group -> collapsedTypeGroups.contains(group.key()));
    }

    static void toggleVisibleTypeGroups() {
        List<String> visibleGroups = typeGroupLayouts().stream().map(TypeGroupLayout::key).toList();
        if (visibleGroups.isEmpty()) return;
        boolean collapse = visibleGroups.stream().anyMatch(group -> !collapsedTypeGroups.contains(group));
        if (collapse) collapsedTypeGroups.addAll(visibleGroups);
        else collapsedTypeGroups.removeAll(visibleGroups);
        RecipeTypeViewConfig.saveCollapsedGroups(Minecraft.getInstance().gameDirectory.toPath(),
                collapsedTypeGroups);
        typeCursorIndex = 0;
        typeKeyboardNavigation = false;
        typeScroll = Mth.clamp(typeScroll, 0, maxTypeScroll());
        status =collapse ? PlayerText.tr("已收起当前显示的全部配方分类。") : PlayerText.tr("已展开当前显示的全部配方分类。");
    }

    static void clearTypeSearchFocus() {
        typeSearchFocused = false;
        if (typeSearchBox != null) typeSearchBox.setFocused(false);
        workshopChrome.blurTypeSearch();
    }

    private static void ensureRecipeIdBox(Font font) {
        if (recipeIdBox != null) return;
        recipeIdBox = new EditBox(font, 0, 0, 100, 12, Component.translatable("screen.kubejs_hand_copy.editor.recipe_id"));
        recipeIdBox.setMaxLength(256);
        recipeIdBox.setBordered(false);
        recipeIdBox.setTextColor(LdlibUiStyle.TEXT_FIELD_TEXT);
        recipeIdBox.setTextShadow(false);
        recipeIdBox.setFilter(value -> !value.contains("\n") && !value.contains("\r"));
        recipeIdBox.setValue(recipeId);
        recipeIdBox.setHint(LdlibUiStyle.textFieldHint(tr("editor.recipe_id_hint")));
        recipeIdBox.setResponder(value -> {
            if (value.equals(recipeId)) return;
            recipeId = value;
            markEditorDraftDirty();
        });
    }

    private static void drawRecipeIdField(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                                          int mouseX, int mouseY) {
        if (ldlibEditorDecorations) {
            WorkshopEditorPanel.recordField("recipe_id", x, y, width, height, recipeId,
                    RecipeCreatorOverlay::applyEditorRecipeId);
            return;
        }
        ensureRecipeIdBox(font);
        LdlibUiStyle.positionTextField(recipeIdBox, x, y, width, height);
        LdlibUiStyle.drawTextFieldBackground(graphics, x, y, width, height, recipeIdBox.isFocused());
        recipeIdBox.render(graphics, mouseX, mouseY, 0.0F);
        idFocused = recipeIdBox.isFocused();
    }

    private static void clearRecipeIdFocus() {
        idFocused = false;
        if (recipeIdBox != null) recipeIdBox.setFocused(false);
    }

    private static void drawEditorTextField(GuiGraphics graphics, Font font, String key, String value,
                                            Consumer<String> setter, Predicate<String> filter,
                                            int x, int y, int width, int height, int mouseX, int mouseY) {
        if (ldlibEditorDecorations) {
            WorkshopEditorPanel.recordField(key, x, y, width, height, value, setter);
            return;
        }
        EditBox box = editorTextFields.get(key);
        if (box == null) {
            box = new EditBox(font, 0, 0, 100, 12, Component.literal(key));
            box.setMaxLength(512);
            box.setBordered(false);
            box.setTextColor(LdlibUiStyle.TEXT_FIELD_TEXT);
            box.setTextShadow(false);
            box.setFilter(filter);
            box.setValue(value);
            box.setResponder(next -> {
                setter.accept(next);
                markEditorDraftDirty();
            });
            editorTextFields.put(key, box);
        } else if (!box.isFocused() && !box.getValue().equals(value)) {
            box.setValue(value);
        }
        LdlibUiStyle.positionTextField(box, x, y, width, height);
        LdlibUiStyle.drawTextFieldBackground(graphics, x, y, width, height, box.isFocused());
        box.render(graphics, mouseX, mouseY, 0.0F);
    }

    private static EditBox focusedEditorTextField() {
        for (EditBox box : editorTextFields.values()) {
            if (box.isFocused()) return box;
        }
        return null;
    }

    private static void clearEditorTextFieldFocus() {
        for (EditBox box : editorTextFields.values()) box.setFocused(false);
        timeFocused = false;
        loopsFocused = false;
        matterCannonWeightFocused = false;
        mekFieldFocused = -1;
        lycheeFieldFocused = -1;
        eidolonFieldFocused = -1;
        ieFieldFocused = -1;
    }

    private static void clearRecipeInputFocus() {
        clearRecipeIdFocus();
        clearEditorTextFieldFocus();
        workshopChrome.blurEditorFields();
    }

    private static void focusEditorTextField(String key, double mouseX, double mouseY) {
        clearRecipeInputFocus();
        EditBox box = editorTextFields.get(key);
        if (box == null) return;
        box.mouseClicked(mouseX, mouseY, 0);
        box.setFocused(true);
        if (key.equals("cooking_time")) timeFocused = true;
        else if (key.equals("assembly_loops")) loopsFocused = true;
        else if (key.equals("matter_cannon_weight")) matterCannonWeightFocused = true;
        else if (key.startsWith("mek:")) mekFieldFocused = Integer.parseInt(key.substring(4));
        else if (key.startsWith("lychee:")) lycheeFieldFocused = Integer.parseInt(key.substring(7));
        else if (key.startsWith("eidolon:")) eidolonFieldFocused = Integer.parseInt(key.substring(8));
        else if (key.startsWith("ie:")) ieFieldFocused = Integer.parseInt(key.substring(3));
    }

    private static void keepStageListCursorVisible(int resultCount, int visibleRows) {
        if (resultCount <= 0) {
            stageListCursor = 0;
            stageRemoveScroll = 0;
            return;
        }
        stageListCursor = Mth.clamp(stageListCursor, 0, resultCount - 1);
        if (stageListCursor < stageRemoveScroll) stageListCursor = stageRemoveScroll;
        else if (stageListCursor >= stageRemoveScroll + visibleRows) {
            stageListCursor = Math.min(resultCount - 1, stageRemoveScroll + visibleRows - 1);
        }
    }

    private static void moveStageListCursor(int direction) {
        List<Integer> matches = filteredStageIndices();
        if (matches.isEmpty()) return;
        stageListCursor = Mth.clamp(stageListCursor + direction, 0, matches.size() - 1);
        int visibleRows = stageListVisibleRows();
        if (stageListCursor < stageRemoveScroll) stageRemoveScroll = stageListCursor;
        else if (stageListCursor >= stageRemoveScroll + visibleRows) {
            stageRemoveScroll = stageListCursor - visibleRows + 1;
        }
    }

    private static void moveStagedRecipe(int index, int direction) {
        if (index < 0 || index >= stagedRecipes.size()) return;
        int target = index + Integer.signum(direction);
        if (target < 0 || target >= stagedRecipes.size()) {
            stageMessage =direction < 0 ? PlayerText.tr("已在暂存列表顶部") : PlayerText.tr("已在暂存列表底部");
            return;
        }

        String title = stagedRecipeIds.get(index).isBlank()
                ? stagedRecipeSummary(index) : stagedRecipeIds.get(index);
        swap(stagedRecipes, index, target);
        swap(stagedRecipeIds, index, target);
        swap(stagedRecipeTypes, index, target);
        swap(stagedOriginalRecipeTypes, index, target);
        swap(stagedGraphDefinitions, index, target);
        swap(stagedEditorDrafts, index, target);

        if (editingStagedIndex == index) editingStagedIndex = target;
        else if (editingStagedIndex == target) editingStagedIndex = index;
        if (lastRemovedStageEntry != null) {
            if (index < target && lastRemovedStageIndex > index && lastRemovedStageIndex <= target) {
                lastRemovedStageIndex--;
            } else if (index > target && lastRemovedStageIndex > target && lastRemovedStageIndex <= index) {
                lastRemovedStageIndex++;
            }
        }

        invalidateStageSearchResults();
        normalizeStagedCopyFilter();
        cachedStageLines = null;
        List<Integer> matches = filteredStageIndices();
        stageListCursor = Math.max(0, matches.indexOf(target));
        keepStageListCursorVisible(matches.size(), stageListVisibleRows());
        if (currentRecipePanel.isOpen()) currentRecipePanel.setStagedRecipes(recipeTreeStagedEntries());
        stageMessage =PlayerText.tr("已将“%s”%s", title, (direction < 0 ? PlayerText.tr("上移") : PlayerText.tr("下移")));
        status =PlayerText.tr("暂存顺序已调整；复制或插入脚本时会按此顺序输出。");
        saveStagedState();
    }

    private static <T> void swap(List<T> values, int first, int second) {
        T value = values.get(first);
        values.set(first, values.get(second));
        values.set(second, value);
    }

    private static void clearStageSearchFocus() {
        stageSearchFocused = false;
        if (stageSearchBox != null) stageSearchBox.setFocused(false);
    }

    private static List<Integer> filteredStageIndices() {
        String query = stageSearchQuery.strip().toLowerCase(Locale.ROOT);
        if (cachedStageSearchResults != null && query.equals(cachedStageSearchQuery)) {
            return cachedStageSearchResults;
        }
        List<Integer> matches = new ArrayList<>();
        for (int index = 0; index < stagedRecipes.size(); index++) {
            String searchable = (stagedRecipeIds.get(index) + " " + stagedRecipeTypes.get(index).name() + " "
                    + stagedRecipeTypes.get(index).label() + " " + stagedOriginalRecipeTypes.get(index) + " "
                    + stagedRecipeSummary(index) + " " + stagedRecipes.get(index)).toLowerCase(Locale.ROOT);
            if (query.isEmpty() || searchable.contains(query)) matches.add(index);
        }
        cachedStageSearchQuery = query;
        cachedStageSearchResults = List.copyOf(matches);
        return cachedStageSearchResults;
    }

    private static void invalidateStageSearchResults() {
        cachedStageSearchQuery = null;
        cachedStageSearchResults = null;
    }

    private static String stagedRecipeSummary(int index) {
        String rawType = stagedOriginalRecipeTypes.get(index);
        String typeName = rawType.isBlank() ? stagedRecipeTypes.get(index).label()
                : "脚本文件代码块".equals(rawType) ? PlayerText.tr(rawType) : rawType;
        String title = stagedRecipeIds.get(index).isBlank() ? PlayerText.tr("新增 #") + (index + 1) : stagedRecipeIds.get(index);
        RecipeDependencyModel.Definition definition = stagedGraphDefinitions.get(index);
        if (definition != null && !definition.outputs().isEmpty()) {
            title = definition.outputs().getFirst().label() + " → " + title;
        }
        return typeName + " · " + title;
    }

    private static int stagePreviewTop() {
        // File-action buttons are stacked full-width (3 × 22 + gaps) when the insert panel is closed.
        return top + (scriptInsertPanel.isOpen() ? 119 : 199);
    }

    private static int stagePreviewBottom() {
        return top + panelHeight - 94;
    }

    private static int stageSearchX() {
        return stageLeft() + 11;
    }

    private static int stageSearchY() {
        return stagePreviewTop() + 2;
    }

    private static int stageSearchWidth() {
        return stageWidth() - 22;
    }

    private static int stageListTop() {
        return stagePreviewTop() + 23;
    }

    private static int stageListVisibleRows() {
        return Math.max(1, (stagePreviewBottom() - stageListTop()) / 22);
    }

    private static int stageVisibleLines() {
        return Math.max(1, (stagePreviewBottom() - stagePreviewTop() - 8) / 11);
    }

    private static void drawStageScrollbar(GuiGraphics graphics, int trackTop, int trackBottom,
                                          int maxScroll, int scroll) {
        int trackHeight = Math.max(STAGE_SCROLLBAR_HANDLE_HEIGHT, trackBottom - trackTop);
        int travel = trackHeight - STAGE_SCROLLBAR_HANDLE_HEIGHT;
        int handleY = trackTop;
        if (maxScroll > 0 && travel > 0) {
            handleY += Math.round(travel * (Mth.clamp(scroll, 0, maxScroll) / (float) maxScroll));
        }
        LdlibUiStyle.drawSmallScroller(graphics, stageLeft() + stageWidth() - 18, handleY, maxScroll > 0);
    }

    private static boolean handleStageScrollbarClick(double mouseX, double mouseY,
                                                     int previewTop, int previewBottom) {
        int trackTop = stageRemoveMode ? stageListTop() : previewTop + 4;
        int trackBottom = stageRemoveMode ? previewBottom - 2 : previewBottom - 4;
        int trackHeight = Math.max(STAGE_SCROLLBAR_HANDLE_HEIGHT, trackBottom - trackTop);
        int visible;
        int maxScroll;
        int scroll;
        if (stageRemoveMode) {
            visible = stageListVisibleRows();
            maxScroll = Math.max(0, filteredStageIndices().size() - visible);
            scroll = stageRemoveScroll;
        } else {
            visible = stageVisibleLines();
            maxScroll = Math.max(0, stagePreviewLines(Minecraft.getInstance().font).size() - visible);
            scroll = stageScroll;
        }
        int x = stageLeft() + stageWidth() - 18;
        if (maxScroll <= 0 || !inside(mouseX, mouseY, x - 3, trackTop,
                STAGE_SCROLLBAR_HIT_WIDTH, trackHeight)) return false;

        int travel = trackHeight - STAGE_SCROLLBAR_HANDLE_HEIGHT;
        int handleY = trackTop + (travel <= 0 ? 0
                : Math.round(travel * (Mth.clamp(scroll, 0, maxScroll) / (float) maxScroll)));
        if (mouseY >= handleY && mouseY < handleY + STAGE_SCROLLBAR_HANDLE_HEIGHT) {
            stageListScrollerDragging = stageRemoveMode;
            stageScrollerDragging = !stageRemoveMode;
            stageScrollerDragOffset = (int) mouseY - handleY;
        } else {
            int pageStep = Math.max(1, visible - 1);
            int direction = mouseY < handleY ? -1 : 1;
            if (stageRemoveMode) {
                stageRemoveScroll = Mth.clamp(stageRemoveScroll + direction * pageStep, 0, maxScroll);
                keepStageListCursorVisible(filteredStageIndices().size(), visible);
            } else {
                stageScroll = Mth.clamp(stageScroll + direction * pageStep, 0, maxScroll);
            }
        }
        return true;
    }

    private static void moveStageScrollbar(double mouseY) {
        int trackTop = stageListScrollerDragging ? stageListTop() : stagePreviewTop() + 4;
        int trackBottom = stageListScrollerDragging ? stagePreviewBottom() - 2 : stagePreviewBottom() - 4;
        int trackHeight = Math.max(STAGE_SCROLLBAR_HANDLE_HEIGHT, trackBottom - trackTop);
        int travel = trackHeight - STAGE_SCROLLBAR_HANDLE_HEIGHT;
        int visible;
        int maxScroll;
        if (stageListScrollerDragging) {
            visible = stageListVisibleRows();
            maxScroll = Math.max(0, filteredStageIndices().size() - visible);
        } else {
            visible = stageVisibleLines();
            maxScroll = Math.max(0, stagePreviewLines(Minecraft.getInstance().font).size() - visible);
        }
        if (maxScroll <= 0 || travel <= 0) {
            if (stageListScrollerDragging) stageRemoveScroll = 0;
            else stageScroll = 0;
            return;
        }
        double offset = Mth.clamp(mouseY - stageScrollerDragOffset - trackTop, 0, travel);
        int value = Mth.clamp((int) Math.round(offset / travel * maxScroll), 0, maxScroll);
        if (stageListScrollerDragging) {
            stageRemoveScroll = value;
            keepStageListCursorVisible(filteredStageIndices().size(), visible);
        } else {
            stageScroll = value;
        }
    }

    private static int stageActionWidth() {
        return (stageWidth() - 28) / 3;
    }

    private static int stageActionX(int index) {
        return stageLeft() + 10 + index * (stageActionWidth() + 4);
    }

    private static int stageFooterActionWidth() {
        return (stageWidth() - 24) / 2;
    }

    private static int stageFooterActionX(int index) {
        return stageLeft() + 10 + index * (stageFooterActionWidth() + 4);
    }

    private static int stageRowUpX(int rowX, int rowWidth) {
        return rowX + rowWidth - 128;
    }

    private static int stageRowDownX(int rowX, int rowWidth) {
        return rowX + rowWidth - 110;
    }

    private static int stageRowRestoreX(int rowX, int rowWidth) {
        return rowX + rowWidth - 88;
    }

    private static int stageRowCopyX(int rowX, int rowWidth) {
        return rowX + rowWidth - 58;
    }

    private static int stageRowDeleteX(int rowX, int rowWidth) {
        return rowX + rowWidth - 20;
    }

    private static List<String> stagePreviewLines(Font font) {
        if (stagedRecipes.isEmpty()) return List.of(PlayerText.tr("暂存区为空。"), PlayerText.tr("填写配方后按 Ctrl+Enter 可快速暂存。"));
        if (cachedStageLines != null && cachedStageFont == font) return cachedStageLines;
        List<String> selectedRecipes = filteredStagedRecipes();
        if (selectedRecipes.isEmpty()) return List.of(PlayerText.tr("当前筛选类型没有配方。"), PlayerText.tr("点击上方按钮切换筛选类型。"));
        String script = RecipeSnippetGenerator.wrapFragments(selectedRecipes, includeEventWrapper);
        int maxWidth = stageScriptPreviewWidth(stageWidth());
        List<String> lines = WorkshopWidgets.wrappedScript(script, maxWidth, font::width);
        cachedStageFont = font;
        cachedStageLines = List.copyOf(lines);
        return cachedStageLines;
    }

    private static void clickStage(double mouseX, double mouseY) {
        int x = stageLeft();
        if (stageRemoveMode && inside(mouseX, mouseY, stageSearchX() + 6, stageSearchY() + 3,
                stageSearchWidth() - 12, 12)) {
            ensureStageSearch(Minecraft.getInstance().font);
            stageSearchBox.mouseClicked(mouseX, mouseY, 0);
            stageSearchBox.setFocused(true);
            stageSearchFocused = true;
            return;
        }
        clearStageSearchFocus();
        if (inside(mouseX, mouseY, x + 10, top + 65, stageWidth() - 20, 22)) {
            includeEventWrapper = !includeEventWrapper;
            cachedStageLines = null;
            stageMessage =includeEventWrapper ? PlayerText.tr("复制时包含事件外壳") : PlayerText.tr("复制时仅输出配方语句");
            stageScroll = 0;
            saveStagedState();
            return;
        }
        if (inside(mouseX, mouseY, x + 10, top + 92, stageWidth() - 20, 22)) {
            cycleStagedCopyFilter(1);
            return;
        }
        if (!scriptInsertPanel.isOpen()) {
            if (inside(mouseX, mouseY, stageActionX(0), top + 119, stageActionWidth(), 22)) {
                openRecipeFile();
                return;
            }
            if (inside(mouseX, mouseY, stageActionX(1), top + 119, stageActionWidth(), 22)) {
                stageRemoveMode = false;
                clearStageSearchFocus();
                clearRecipeInputFocus();
                pickingInput = pickingOutput = pickingAssemblyStep = pickingLycheePredicate = -1;
                currentRecipePanel.close();
                scriptInsertPanel.open();
                return;
            }
            if (inside(mouseX, mouseY, stageActionX(2), top + 119, stageActionWidth(), 22)) {
                stageRemoveMode = false;
                stageMessage = scriptInsertPanel.reloadScriptsAndRecipes();
                return;
            }
        }
        if (inside(mouseX, mouseY, stageFooterActionX(0), top + panelHeight - 70, stageFooterActionWidth(), 22)) {
            copyFilteredStagedRecipes();
            return;
        }
        if (inside(mouseX, mouseY, stageFooterActionX(1), top + panelHeight - 70, stageFooterActionWidth(), 22)) {
            organizeStagedCode();
            return;
        }
        int previewTop = stagePreviewTop();
        int previewBottom = stagePreviewBottom();
        int listTop = stageListTop();
        int rowHeight = 22;
        if (handleStageScrollbarClick(mouseX, mouseY, previewTop, previewBottom)) return;
        if (stageRemoveMode && inside(mouseX, mouseY, x + 11, listTop,
                stageWidth() - 34, previewBottom - listTop - 3)) {
            int rowOffset = (int) (mouseY - listTop);
            if (rowOffset % rowHeight < rowHeight - 2) {
                int visible = rowOffset / rowHeight;
                List<Integer> matches = filteredStageIndices();
                int visibleRows = Math.max(1, (previewBottom - listTop) / rowHeight);
                int maxScroll = Math.max(0, matches.size() - visibleRows);
                stageRemoveScroll = Mth.clamp(stageRemoveScroll, 0, maxScroll);
                int matchIndex = stageRemoveScroll + visible;
                if (visible >= 0 && visible < visibleRows && matchIndex >= 0 && matchIndex < matches.size()) {
                    stageListCursor = matchIndex;
                    int index = matches.get(matchIndex);
                    int rowX = x + 11;
                    int rowWidth = stageWidth() - 34;
                    if (inside(mouseX, mouseY, stageRowUpX(rowX, rowWidth), listTop + visible * rowHeight + 1, 16, 18)) {
                        moveStagedRecipe(index, -1);
                    } else if (inside(mouseX, mouseY, stageRowDownX(rowX, rowWidth), listTop + visible * rowHeight + 1, 16, 18)) {
                        moveStagedRecipe(index, 1);
                    } else if (inside(mouseX, mouseY, stageRowDeleteX(rowX, rowWidth), listTop + visible * rowHeight + 1, 16, 18)) {
                        removeStagedRecipe(index);
                    } else if (inside(mouseX, mouseY, stageRowCopyX(rowX, rowWidth), listTop + visible * rowHeight + 1, 34, 18)) {
                        copyStagedRecipe(index);
                    } else if (inside(mouseX, mouseY, stageRowRestoreX(rowX, rowWidth), listTop + visible * rowHeight + 1, 26, 18)) {
                        restoreStagedRecipeToEditor(index);
                    } else {
                        copyStagedRecipe(index);
                    }
                }
            }
            return;
        }
        if (inside(mouseX, mouseY, stageActionX(0), top + panelHeight - 42, stageActionWidth(), 22)) {
            undoOrRestoreStagedRecipe();
            return;
        }
        if (inside(mouseX, mouseY, stageActionX(1), top + panelHeight - 42, stageActionWidth(), 22)) {
            if (stagedRecipes.isEmpty()) {
                stageMessage =PlayerText.tr("暂存区为空");
                stageRemoveMode = false;
                clearStageSearchFocus();
            } else {
                stageRemoveMode = !stageRemoveMode;
                stageRemoveScroll = 0;
                stageListCursor = 0;
                clearStageSearchFocus();
                stageMessage =stageRemoveMode ? PlayerText.tr("Ctrl+F搜索 · ↑↓选择 · Alt+↑↓排序 · Enter复制 · R还原 · Shift+R新建副本 · Del删除 · Esc退出") : PlayerText.tr("已退出单条管理");
            }
            return;
        }
        if (inside(mouseX, mouseY, stageActionX(2), top + panelHeight - 42, stageActionWidth(), 22)) {
            stagedRecipes.clear();
            stagedRecipeIds.clear();
            stagedRecipeTypes.clear();
            stagedOriginalRecipeTypes.clear();
            stagedGraphDefinitions.clear();
            stagedEditorDrafts.clear();
            editingStagedIndex = -1;
            lastRemovedStageEntry = null;
            lastRemovedStageIndex = -1;
            stagedCopyFilter = null;
            stageRemoveMode = false;
            clearStageSearchFocus();
            if (stageSearchBox != null) stageSearchBox.setValue("");
            else stageSearchQuery = "";
            invalidateStageSearchResults();
            cachedStageLines = null;
            stageScroll = 0;
            stageRemoveScroll = 0;
            if (currentRecipePanel.isOpen()) currentRecipePanel.setStagedRecipes(recipeTreeStagedEntries());
            stageMessage =PlayerText.tr("暂存区已清空");
            saveStagedState();
        }
    }

    private static void copyStagedRecipe(int index) {
        Minecraft minecraft = Minecraft.getInstance();
        String fragment = stagedRecipes.get(index);
        minecraft.keyboardHandler.setClipboard(
                RecipeSnippetGenerator.wrapFragments(List.of(fragment), includeEventWrapper));
        String title = stagedRecipeIds.get(index).isBlank()
                ? stagedRecipeTypes.get(index).label() + " #" + (index + 1)
                : stagedRecipeIds.get(index);
        stageMessage =PlayerText.tr("已复制“%s”", title);
        status =PlayerText.tr("已复制单条暂存配方。");
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(
                    Component.translatable("screen.kubejs_hand_copy.recipe_copied"), true);
        }
    }

    private static void copyFilteredStagedRecipes() {
        List<String> selectedRecipes = filteredStagedRecipes();
        if (selectedRecipes.isEmpty()) {
            stageMessage =stagedRecipes.isEmpty() ? PlayerText.tr("请先生成配方") : PlayerText.tr("当前类型没有暂存配方");
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.keyboardHandler.setClipboard(
                RecipeSnippetGenerator.wrapFragments(selectedRecipes, includeEventWrapper));
        stageMessage =stagedCopyFilter == null ? PlayerText.tr("已复制全部暂存配方") : PlayerText.tr("已复制当前配方类型");
        status =stagedCopyFilter == null ? PlayerText.tr("已复制暂存区中的全部配方。") : PlayerText.tr("已复制筛选类型中的配方。");
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.translatable("screen.kubejs_hand_copy.recipe_copied"), true);
        }
    }

    private static void organizeStagedCode() {
        if (stagedRecipes.isEmpty()) {
            stageMessage =PlayerText.tr("暂存区为空");
            return;
        }
        organizeStageOutput = !organizeStageOutput;
        cachedStageLines = null;
        stageScroll = 0;
        stageRemoveMode = false;
        clearStageSearchFocus();
        stageMessage =organizeStageOutput ? PlayerText.tr("已开启代码整理") : PlayerText.tr("已恢复暂存顺序");
        if (organizeStageOutput) {
            RecipeCodeOrganizer.Result result = RecipeCodeOrganizer.organize(selectedStagedEntries());
            status =PlayerText.tr("参与整理：%s 条新增配方和 %s 条移除语句。%s", result.organizedRecipes(), result.groupedRemovals(), (result.skippedSegments() > 0 ? PlayerText.tr("部分有顺序依赖的代码保持原顺序。") : ""));
        } else {
            status =PlayerText.tr("预览、复制和插入将使用原暂存顺序。");
        }
        saveStagedState();
    }

    private static void restoreStagedRecipeToEditor(int index) {
        restoreStagedRecipeToEditor(index, false);
    }

    private static void restoreStagedRecipeToEditor(int index, boolean asNewRecipe) {
        if (index < 0 || index >= stagedRecipes.size() || index >= stagedEditorDrafts.size()) return;
        boolean restoringExistingRecipe = stagedRecipeTypes.get(index) == RecipeSnippetGenerator.Type.EXISTING;
        RecipeEditorDraft draft = stagedEditorDrafts.get(index);
        RegistryAccess registryAccess = Minecraft.getInstance().level != null
                ? Minecraft.getInstance().level.registryAccess()
                : Minecraft.getInstance().getConnection() != null
                ? Minecraft.getInstance().getConnection().registryAccess() : null;
        if (registryAccess == null) {
            stageMessage =PlayerText.tr("当前没有可用的物品注册表，无法还原");
            return;
        }
        if (draft == null) {
            RecipeSnippetGenerator.Type stagedType = stagedRecipeTypes.get(index);
            RecipeDependencyModel.Definition definition = index < stagedGraphDefinitions.size()
                    ? stagedGraphDefinitions.get(index) : null;
            try {
                draft = RecipeEditorDraftRecovery.recover(stagedType, stagedOriginalRecipeTypes.get(index),
                        stagedRecipeIds.get(index), definition, stagedRecipes.get(index), registryAccess);
            } catch (RuntimeException exception) {
                stageMessage =PlayerText.tr("恢复失败：%s", (exception.getMessage() == null
                        ? exception.getClass().getSimpleName() : exception.getMessage()));
                return;
            }
            if (draft == null) {
                stageMessage =PlayerText.tr("无法从此暂存配方恢复编辑数据");
                return;
            }
            stagedEditorDrafts.set(index, draft);
            saveStagedState();
        }
        if (!applyEditorDraft(draft, registryAccess, asNewRecipe, index)) return;
        stageMessage =asNewRecipe ? PlayerText.tr("已从暂存配方新建副本；原配方保留，可修改后生成") : restoringExistingRecipe ? PlayerText.tr("已还原可识别内容；请检查条件和参数后再生成") : PlayerText.tr("已还原到左侧加工区；再次生成会更新这条暂存配方");
        status =asNewRecipe ? PlayerText.tr("已载入暂存配方副本；请修改 ID 或材料后生成新配方。") : restoringExistingRecipe ? PlayerText.tr("配方已载入编辑器；复合条件可能需要手动补回，请核对完整 JSON 后再生成。") : PlayerText.tr("配方草稿已还原，可以继续修改输入、输出和参数。");
        markEditorDraftDirty();
    }

    private static boolean applyEditorDraft(RecipeEditorDraft draft, RegistryAccess registryAccess,
                                            boolean asNewRecipe, int stageIndex) {
        try {
            type = RecipeSnippetGenerator.Type.valueOf(draft.type());
        } catch (IllegalArgumentException exception) {
            stageMessage =PlayerText.tr("配方类型无效，无法还原");
            return false;
        }

        Arrays.fill(inputs, null);
        RecipeEditorDraft.IngredientData[] savedInputs = draft.inputs();
        for (int slot = 0; slot < Math.min(inputs.length, savedInputs.length); slot++) {
            if (savedInputs[slot] != null) inputs[slot] = savedInputs[slot].restore(registryAccess);
        }
        Arrays.fill(outputs, null);
        RecipeEditorDraft.IngredientData[] savedOutputs = draft.outputs();
        for (int slot = 0; slot < Math.min(outputs.length, savedOutputs.length); slot++) {
            if (savedOutputs[slot] != null) outputs[slot] = savedOutputs[slot].restore(registryAccess);
        }
        Arrays.fill(outputChances, 1.0);
        double[] savedChances = draft.outputChances();
        System.arraycopy(savedChances, 0, outputChances, 0, Math.min(savedChances.length, outputChances.length));
        recipeId = asNewRecipe ? "" : draft.recipeId();
        if (recipeIdBox != null) recipeIdBox.setValue(recipeId);
        cookingTime = draft.cookingTime();
        assemblyLoops = draft.assemblyLoops();
        matterCannonWeight = draft.matterCannonWeight();
        copyDraftFields(draft.mekFields(), mekFields);
        copyDraftFields(draft.lycheeFields(), lycheeFields);
        copyDraftFields(draft.eidolonFields(), eidolonFields);
        copyDraftFields(draft.ieFields(), ieFields);
        Arrays.fill(miInputChances, 1.0);
        double[] savedMiInputChances = draft.miInputChances();
        System.arraycopy(savedMiInputChances, 0, miInputChances, 0,
                Math.min(savedMiInputChances.length, miInputChances.length));
        heatLevel = Mth.clamp(draft.heatLevel(), 0, 2);
        assemblySteps.clear();
        for (RecipeEditorDraft.AssemblyStepData savedStep : draft.assemblySteps()) {
            if (savedStep == null) continue;
            SequencedAssemblyStep step = new SequencedAssemblyStep();
            try {
                step.operation(SequencedAssemblyStep.Operation.valueOf(savedStep.operation()));
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            if (savedStep.ingredient() != null) step.ingredient(savedStep.ingredient().restore(registryAccess));
            assemblySteps.add(step);
        }
        assemblyStepScroll = 0;
        disableOldRecipe = !asNewRecipe && draft.disableOldRecipe();
        oldRecipeIdsToRemove.clear();
        if (!asNewRecipe) {
            for (String id : draft.oldRecipeIds()) {
                ResourceLocation parsed = ResourceLocation.tryParse(id);
                if (parsed != null) oldRecipeIdsToRemove.add(parsed);
            }
        }
        oldRecipeTargetSlot = asNewRecipe ? 0 : draft.oldRecipeTargetSlot();
        oldRecipeTargetItemId = asNewRecipe ? "" : draft.oldRecipeTargetItemId();
        selectingOldRecipe = false;
        oldRecipeSelectionPrompt = "";
        editingStagedIndex = asNewRecipe ? -1 : stageIndex;
        hasSelectedRecipeType = true;
        page = Page.EDIT;
        clearRecipeInputFocus();
        clearRecipeIdFocus();
        pickingInput = pickingOutput = pickingAssemblyStep = pickingLycheePredicate = -1;
        return true;
    }

    private static boolean canRestoreStagedRecipe(int index) {
        if (index < 0 || index >= stagedRecipes.size() || index >= stagedEditorDrafts.size()) return false;
        if (stagedEditorDrafts.get(index) != null) return true;
        RecipeDependencyModel.Definition definition = index < stagedGraphDefinitions.size()
                ? stagedGraphDefinitions.get(index) : null;
        return RecipeEditorDraftRecovery.canRecover(stagedRecipeTypes.get(index),
                stagedOriginalRecipeTypes.get(index), definition, stagedRecipes.get(index));
    }

    private static void copyDraftFields(String[] saved, String[] target) {
        Arrays.fill(target, "");
        int length = Math.min(saved.length, target.length);
        for (int index = 0; index < length; index++) {
            target[index] = saved[index] == null ? "" : saved[index];
        }
    }

    private static RecipeEditorDraft captureEditorDraft(RegistryAccess registryAccess) {
        RecipeEditorDraft.IngredientData[] inputData = new RecipeEditorDraft.IngredientData[inputs.length];
        RecipeEditorDraft.IngredientData[] outputData = new RecipeEditorDraft.IngredientData[outputs.length];
        for (int index = 0; index < inputs.length; index++) {
            inputData[index] = RecipeEditorDraft.IngredientData.capture(inputs[index], registryAccess);
        }
        for (int index = 0; index < outputs.length; index++) {
            outputData[index] = RecipeEditorDraft.IngredientData.capture(outputs[index], registryAccess);
        }
        RecipeEditorDraft.AssemblyStepData[] stepData = assemblySteps.stream()
                .map(step -> new RecipeEditorDraft.AssemblyStepData(step.operation().name(),
                        RecipeEditorDraft.IngredientData.capture(step.ingredient(), registryAccess)))
                .toArray(RecipeEditorDraft.AssemblyStepData[]::new);
        return new RecipeEditorDraft(type.name(), recipeId, inputData, outputData, outputChances,
                cookingTime, assemblyLoops, matterCannonWeight, mekFields, lycheeFields, eidolonFields,
                ieFields, heatLevel, stepData, disableOldRecipe,
                oldRecipeIdsToRemove.stream().map(ResourceLocation::toString).toArray(String[]::new),
                oldRecipeTargetSlot, oldRecipeTargetItemId, miInputChances);
    }

    private static void undoOrRestoreStagedRecipe() {
        if (lastRemovedStageEntry != null) {
            restoreLastRemovedStageRecipe();
        } else if (!stagedRecipes.isEmpty()) {
            removeStagedRecipe(stagedRecipes.size() - 1);
        } else {
            stageMessage =PlayerText.tr("暂存区为空");
        }
    }

    private static void removeStagedRecipe(int index) {
        String title = stagedRecipeIds.get(index).isBlank()
                ? stagedRecipeTypes.get(index).label() + " #" + (index + 1)
                : stagedRecipeIds.get(index);
        lastRemovedStageEntry = new RecipeStageStore.Entry(stagedRecipes.get(index), stagedRecipeIds.get(index),
                stagedRecipeTypes.get(index).name(), stagedOriginalRecipeTypes.get(index),
                stagedGraphDefinitions.get(index), stagedEditorDrafts.get(index));
        lastRemovedStageIndex = index;
        stagedRecipes.remove(index);
        stagedRecipeIds.remove(index);
        stagedRecipeTypes.remove(index);
        stagedOriginalRecipeTypes.remove(index);
        stagedGraphDefinitions.remove(index);
        stagedEditorDrafts.remove(index);
        if (editingStagedIndex == index) editingStagedIndex = -1;
        else if (editingStagedIndex > index) editingStagedIndex--;
        invalidateStageSearchResults();
        normalizeStagedCopyFilter();
        cachedStageLines = null;
        stageScroll = 0;
        stageRemoveScroll = Math.clamp(stageRemoveScroll, 0, Math.max(0, stagedRecipes.size() - 1));
        if (stagedRecipes.isEmpty()) {
            stageRemoveMode = false;
            clearStageSearchFocus();
        }
        if (currentRecipePanel.isOpen()) currentRecipePanel.setStagedRecipes(recipeTreeStagedEntries());
        stageMessage =PlayerText.tr("已移除“%s”", title);
        saveStagedState();
    }

    private static void restoreLastRemovedStageRecipe() {
        RecipeStageStore.Entry entry = lastRemovedStageEntry;
        if (entry == null) return;
        if (!entry.recipeId().isBlank() && stagedRecipeIds.contains(entry.recipeId())) {
            stageMessage =PlayerText.tr("相同配方 ID 已暂存，无法还原");
            return;
        }

        RecipeSnippetGenerator.Type type;
        try {
            type = RecipeSnippetGenerator.Type.valueOf(entry.type());
        } catch (IllegalArgumentException exception) {
            stageMessage =PlayerText.tr("配方类型无效，无法还原");
            lastRemovedStageEntry = null;
            lastRemovedStageIndex = -1;
            return;
        }
        int index = Mth.clamp(lastRemovedStageIndex, 0, stagedRecipes.size());
        stagedRecipes.add(index, entry.fragment());
        stagedRecipeIds.add(index, entry.recipeId());
        stagedRecipeTypes.add(index, type);
        stagedOriginalRecipeTypes.add(index, entry.originalRecipeType());
        stagedGraphDefinitions.add(index, entry.definition());
        stagedEditorDrafts.add(index, entry.draft());
        invalidateStageSearchResults();
        lastRemovedStageEntry = null;
        lastRemovedStageIndex = -1;
        stageRemoveMode = false;
        clearStageSearchFocus();
        normalizeStagedCopyFilter();
        cachedStageLines = null;
        stageScroll = 0;
        stageRemoveScroll = 0;
        if (currentRecipePanel.isOpen()) currentRecipePanel.setStagedRecipes(recipeTreeStagedEntries());
        stageMessage =PlayerText.tr("已还原删除的配方");
        saveStagedState();
    }

    private static void openRecipeTree() {
        stageRemoveMode = false;
        clearStageSearchFocus();
        treeFullscreen = false;
        clearMultiSlotSelection();
        clearInputTagPicker();
        clearRecipeInputFocus();
        pickingInput = pickingOutput = pickingAssemblyStep = pickingLycheePredicate = -1;
        scriptInsertPanel.close();
        currentRecipePanel.setStagedRecipes(recipeTreeStagedEntries());
        currentRecipePanel.open();
    }

    private static void openRecipeFile() {
        stageRemoveMode = false;
        clearStageSearchFocus();
        try {
            Path recipeFile = scriptInsertPanel.targetPath();
            Files.createDirectories(recipeFile.getParent());
            if (Files.notExists(recipeFile)) {
                String template = PlayerText.tr("// 配方编辑器生成的 KubeJS 配方放在此文件中。\n")
                        + PlayerText.tr("// 暂存区复制完整代码后可直接粘贴；关闭 ServerEvents 外壳时，请粘贴到已有的 recipes 事件内部。\n");
                try {
                    Files.writeString(recipeFile, template, StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                } catch (FileAlreadyExistsException ignored) {
                    // The file may have been created after the existence check.
                }
            }
            if (scriptInsertPanel.isOpen()) scriptInsertPanel.open();
            Util.getPlatform().openFile(recipeFile.toFile());
            stageMessage =PlayerText.tr("已打开脚本：%s", recipeFile.getFileName());
        } catch (Exception exception) {
            String detail = exception.getMessage() == null
                    ? exception.getClass().getSimpleName() : exception.getMessage();
            stageMessage = Component.translatable("screen.kubejs_hand_copy.stage.recipe_file_open_failed", detail).getString();
        }
    }

    private static int drawHintLines(GuiGraphics graphics, Font font, String text, int x, int y, int width, int color) {
        int lineY = y;
        for (String line : WorkshopWidgets.wrapped(font, text, width)) {
            graphics.drawString(font, line, x, lineY, color, false);
            lineY += 11;
        }
        return lineY;
    }

    /** Wrap width for editor helper text drawn at {@link #EDITOR_HINT_X}. */
    static int editorHintWidth(int formWidth) {
        return Math.max(1, formWidth - EDITOR_HINT_X - EDITOR_HINT_RIGHT_GUARD);
    }

    /**
     * The slot hint and, when the editor has input slots, the multi-select hint.
     * They are separate paragraphs so a wrap cannot split "Shift+click input" across lines.
     */
    static List<String> editorHintParagraphs(String primary, String multi) {
        List<String> paragraphs = new ArrayList<>();
        if (primary != null && !primary.isBlank()) paragraphs.add(primary.strip());
        if (multi != null && !multi.isBlank()) paragraphs.add(multi.strip());
        return paragraphs;
    }

    private static void drawEditor(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        boolean jeiRecipeAction = type == RecipeSnippetGenerator.Type.REMOVE;
        if (!jeiRecipeAction) {
            graphics.drawString(font, tr("editor.recipe_id"), left + 16, top + 53, COLOR_TEXT, false);
            drawRecipeIdField(graphics, font, left + 122, top + 44, recipeIdFieldWidth(), 26, mouseX, mouseY);
        }

        if (type == RecipeSnippetGenerator.Type.REMOVE) {
            drawJeiRecipeActionPanel(graphics, font, mouseX, mouseY);
        } else {
            drawRecipeGrid(graphics, font, mouseX, mouseY);
            if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY) {
                drawSequenceControls(graphics, font, mouseX, mouseY);
            } else {
                if (AdditionalRecipeCompatibility.supports(type)) drawAdditionalFields(graphics, font, mouseX, mouseY);
                else {
                if (DieselRecipeCompatibility.supports(type)) drawDieselFields(graphics, font, mouseX, mouseY);
                if (isMekanismType()) drawMekFields(graphics, font, mouseX, mouseY);
                if (isLycheeType()) drawLycheeFields(graphics, font, mouseX, mouseY);
                if (isEidolonType()) drawEidolonFields(graphics, font, mouseX, mouseY);
                if (isIeType() || isPneumaticType()) drawIeFields(graphics, font, mouseX, mouseY);
                if (isMIMachineType()) drawMIMachineFields(graphics, font, mouseX, mouseY);
                if (isPneumaticType()) drawPneumaticTradeKindButtons(graphics, font, mouseX, mouseY);
                }
                int hintY = AdditionalRecipeCompatibility.supports(type) ? top + AdditionalRecipeCompatibility.hintTop(type) : DieselRecipeCompatibility.supports(type) ? top + 279 : isMIMachineType() ? (MiAddRecipeCompatibility.supports(type) ? top + 310 : top + machineSlotLayout().hintY()) : isMekanismType() ? mekHintY() : isLycheeType() ? lycheeHintY()
                        : isEidolonType() ? eidolonHintY()
                        : isPneumaticType() ? ieHintY()
                        : isIeType() ? ieHintY()
                        : type == RecipeSnippetGenerator.Type.CREATE_MECHANICAL
                        ? top + 298 : supportsFluids() ? top + 279
                        : isVanillaCraftingGrid() ? top + craftingGridLayout().hintY() : top + 219;
                String selectHint = MiAddRecipeCompatibility.supports(type)
                        ? tr("editor.hint.mi_add")
                        : isMIMachineType()
                        ? Component.translatable("screen.kubejs_hand_copy.mi.hint").getString()
                        : isLycheeType()
                        ? Component.translatable(inputSlotCount() == 0
                                ? "screen.kubejs_hand_copy.lychee.hint.trigger_only"
                                : "screen.kubejs_hand_copy.lychee.hint.select_items").getString()
                        : isEidolonType() ? Component.translatable("screen.kubejs_hand_copy.eidolon.hint").getString()
                        : isPneumaticType() ? Component.translatable("screen.kubejs_hand_copy.pneumatic.hint").getString()
                        : isIeType() ? Component.translatable("screen.kubejs_hand_copy.ie.hint").getString()
                        : type == RecipeSnippetGenerator.Type.MEK_CHEMICAL_INFUSING
                        ? tr("editor.hint.mek_chemical")
                        : Ae2csRecipeCompatibility.special(type)
                        ? tr("editor.hint.special_category")
                        : BotaniaRecipeCompatibility.supports(type)
                        ? BotaniaRecipeCompatibility.info(type).inputSlots() == 0
                        ? tr("editor.hint.special_empty")
                        : BotaniaRecipeCompatibility.stateType(type)
                        ? tr("editor.hint.blocks")
                        : tr("editor.hint.botania_items")
                        : usesFluidInput() ? tr("editor.hint.items_or_fluids")
                        : tr("editor.hint.items");
                int hintWidth = editorHintWidth(formWidth());
                int hintLineY = hintY;
                for (String paragraph : editorHintParagraphs(selectHint,
                        inputSlotCount() > 0 ? tr("editor.hint.multi") : null)) {
                    hintLineY = drawHintLines(graphics, font, paragraph, left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                }
                if (LtxRecipeCompatibility.supports(type)) {
                    hintLineY = drawHintLines(graphics, font, tr("editor.hint.ltx_amount"), left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                    hintLineY = drawHintLines(graphics, font, tr("editor.hint.ltx_chance"), left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                } else if (Ae2csRecipeCompatibility.supports(type) && !Ae2csRecipeCompatibility.special(type)) {
                    hintLineY = drawHintLines(graphics, font, tr("editor.hint.scroll_both"), left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                } else if (BotaniaRecipeCompatibility.supports(type)) {
                    String botaniaHint = BotaniaRecipeCompatibility.stateType(type)
                            ? tr("editor.hint.botania_state")
                            : BotaniaRecipeCompatibility.info(type).inputSlots() == 0
                            ? tr("editor.hint.special_empty")
                            : tr("editor.hint.botania_unordered");
                    hintLineY = drawHintLines(graphics, font, botaniaHint, left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                    if (type == RecipeSnippetGenerator.Type.BOTANIA_MANA_INFUSION) {
                        hintLineY = drawHintLines(graphics, font, tr("editor.hint.botania_catalyst"), left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                    }
                } else if (isCreateProcessingType()) {
                    String countHint = supportsSizedItemInput()
                            ? tr("editor.hint.create_sized")
                            : tr("editor.hint.create_output");
                    hintLineY = drawHintLines(graphics, font, countHint, left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                } else if (isMekanismType() && (inputSlotCount() > 0 || outputSlotCount() > 0)) {
                    hintLineY = drawHintLines(graphics, font, tr("editor.hint.mek_scroll"), left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                } else if (isLycheeType()) {
                    String quantityHint = Component.translatable(inputSlotCount() > 0
                            ? "screen.kubejs_hand_copy.lychee.hint.quantity_and_chance"
                            : "screen.kubejs_hand_copy.lychee.hint.chance_only").getString();
                    hintLineY = drawHintLines(graphics, font, quantityHint, left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                    if (hasLycheePredicateFields()) {
                        hintLineY = drawHintLines(graphics, font,
                                Component.translatable("screen.kubejs_hand_copy.lychee.hint.predicate").getString(),
                                left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                    }
                }
                if (!LtxRecipeCompatibility.supports(type)
                        && (supportsFluids() && !isMIMachineType() || isPneumaticType() && usesFluidInput()
                        || AdditionalRecipeCompatibility.supports(type) && (!AdditionalRecipeCompatibility.spec(type).fluidIn().isEmpty()
                        || !AdditionalRecipeCompatibility.spec(type).fluidOut().isEmpty()))) {
                    hintLineY = drawHintLines(graphics, font, tr("editor.hint.fluid_scroll"), left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                }
                if (type == RecipeSnippetGenerator.Type.APPLIED_TRANSFORM_FLUID) {
                    hintLineY = drawHintLines(graphics, font, tr("editor.hint.transform_fluid"), left + EDITOR_HINT_X, hintLineY, hintWidth, COLOR_SECONDARY);
                }
            }
            drawOldRecipeControls(graphics, font, mouseX, mouseY);
        }

        if (isCookingType()) {
            graphics.drawString(font, tr("editor.cooking_time"), left + 16, top + 251, COLOR_TEXT, false);
            drawEditorTextField(graphics, font, "cooking_time", cookingTime, value -> cookingTime = value,
                    SINGLE_LINE_INPUT, left + 104, top + 245, 76, 26, mouseX, mouseY);
            graphics.drawString(font, tr("editor.ticks"), left + 188, top + 251, COLOR_SECONDARY, false);
        }
        if (supportsFluids() || DieselRecipeCompatibility.supports(type) && DieselRecipeCompatibility.heat(type)) {
            drawButton(graphics, font, left + formWidth() - 150, top + 235, 132, 23,
                    heatConditionLabel(), mouseX, mouseY, false);
        }
        if (type == RecipeSnippetGenerator.Type.APPLIED_MATTER_CANNON) {
            int weightX = left + formWidth() - 220;
            graphics.drawString(font, tr("editor.ammo_weight"), weightX, top + 112, COLOR_TEXT, false);
            drawEditorTextField(graphics, font, "matter_cannon_weight", matterCannonWeight,
                    value -> matterCannonWeight = value, DECIMAL_INPUT,
                    weightX, top + 132, 150, 26, mouseX, mouseY);
        }

        drawSeparator(graphics, left + 14, top + panelHeight - 54, formWidth() - 28);
        String hoveredDescription = hoveredSlotDescription(mouseX, mouseY);
        String message = clipped(font, hoveredDescription == null ? status : hoveredDescription, formWidth() - 34);
        graphics.drawString(font, message, left + 16, top + panelHeight - 44, COLOR_ACCENT, false);
        String primaryAction = type == RecipeSnippetGenerator.Type.REMOVE
                ? jeiRecipeSelectionAction == JeiRecipeSelectionAction.REMOVE ? tr("editor.jei_picking") : tr("editor.jei_remove")
                : tr("editor.generate");
        drawButton(graphics, font, left + formWidth() - 224, top + panelHeight - 35, 126, 23,
                primaryAction, mouseX, mouseY, true);
        if (inside(mouseX, mouseY, left + formWidth() - 224, top + panelHeight - 35, 126, 23)) {
            LdlibUiStyle.drawTooltip(graphics, font, Component.translatable("screen.kubejs_hand_copy.editor.generate_shortcut"), mouseX, mouseY,
                    left, top, formWidth(), panelHeight);
        }
        drawButton(graphics, font, left + formWidth() - 88, top + panelHeight - 35, 72, 23,
                tr("editor.close"), mouseX, mouseY, false);
    }

    private static void drawJeiRecipeActionPanel(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        drawPanelTexture(graphics, left + 18, top + 90, formWidth() - 36, 156);
        graphics.drawString(font, tr("editor.remove.title"),
                left + 32, top + 108, COLOR_TEXT, false);
        graphics.drawString(font, tr("editor.remove.step1"), left + 32, top + 132, COLOR_SECONDARY, false);
        int removeTextWidth = Math.max(1, formWidth() - 64);
        drawWrappedPanelText(graphics, font, tr("editor.remove.step2"), left + 32, top + 148,
                removeTextWidth, COLOR_SECONDARY);
        String outcome = tr("editor.remove.outcome");
        drawWrappedPanelText(graphics, font, outcome, left + 32, top + 174,
                removeTextWidth, COLOR_ACCENT);
        if (jeiRecipeSelectionAction != JeiRecipeSelectionAction.NONE) {
            drawWrappedPanelText(graphics, font, tr("editor.remove.active"), left + 32, top + 204,
                    removeTextWidth, COLOR_ACCENT);
        }
    }

    private static void drawOldRecipeControls(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (type == RecipeSnippetGenerator.Type.REMOVE
                || type == RecipeSnippetGenerator.Type.EXISTING
                || outputSlotCount() == 0 && type != RecipeSnippetGenerator.Type.IE_MINERAL_MIX) return;
        int x = oldRecipeControlsX();
        int y = oldRecipeControlsY();
        boolean checkboxHovered = inside(mouseX, mouseY, x, y, oldRecipeCheckboxWidth(), 20);
        LdlibUiStyle.drawCheckbox(graphics, x + 2, y + 4, disableOldRecipe, checkboxHovered);
        graphics.drawString(font, tr("editor.old_recipe"), x + 28, y + 6,
                checkboxHovered ? COLOR_ACCENT : COLOR_TEXT, false);
        String selection = oldRecipeIdsToRemove.isEmpty() ? tr("editor.old_recipe_pick")
                : tr("editor.old_recipe_count", oldRecipeIdsToRemove.size());
        int selectX = x + oldRecipeCheckboxWidth() + OLD_RECIPE_CONTROL_GAP;
        int clearX = selectX + OLD_RECIPE_SELECT_WIDTH + OLD_RECIPE_CONTROL_GAP;
        drawButton(graphics, font, selectX, y, OLD_RECIPE_SELECT_WIDTH, 20, selection, mouseX, mouseY,
                !oldRecipeTargetStack().isEmpty());
        drawButton(graphics, font, clearX, y, OLD_RECIPE_CLEAR_WIDTH, 20, "×", mouseX, mouseY,
                !oldRecipeIdsToRemove.isEmpty());
        if (checkboxHovered) {
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.translatable("screen.kubejs_hand_copy.editor.old_recipe_tooltip"),
                    mouseX, mouseY, left, top, formWidth(), panelHeight);
        } else if (inside(mouseX, mouseY, selectX, y, OLD_RECIPE_SELECT_WIDTH, 20)) {
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.translatable(oldRecipeTargetStack().isEmpty()
                            ? "screen.kubejs_hand_copy.editor.old_recipe_need_output"
                            : "screen.kubejs_hand_copy.editor.old_recipe_select"),
                    mouseX, mouseY, left, top, formWidth(), panelHeight);
        } else if (inside(mouseX, mouseY, clearX, y, OLD_RECIPE_CLEAR_WIDTH, 20)) {
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.translatable("screen.kubejs_hand_copy.editor.old_recipe_clear"),
                    mouseX, mouseY, left, top, formWidth(), panelHeight);
        }
    }

    private static boolean hasOldRecipeControls() {
        return type != RecipeSnippetGenerator.Type.REMOVE
                && type != RecipeSnippetGenerator.Type.EXISTING
                && (outputSlotCount() > 0 || type == RecipeSnippetGenerator.Type.IE_MINERAL_MIX);
    }

    private static int oldRecipeControlsX() {
        return left + formWidth() - oldRecipeControlsWidth();
    }

    static int oldRecipeCheckboxWidth() {
        int label = 0;
        try {
            var minecraft = Minecraft.getInstance();
            if (minecraft != null && minecraft.font != null) {
                label = minecraft.font.width(tr("editor.old_recipe"));
            }
        } catch (RuntimeException ignored) {
            // Headless layout tests still use the minimum width.
        }
        return Math.max(OLD_RECIPE_CHECKBOX_MIN_WIDTH, 28 + label + 6);
    }

    static int oldRecipeControlsWidth() {
        return oldRecipeCheckboxWidth() + OLD_RECIPE_SELECT_WIDTH + OLD_RECIPE_CLEAR_WIDTH
                + OLD_RECIPE_CONTROL_GAP * 2;
    }

    private static int oldRecipeControlsY() {
        return top + 44;
    }

    private static int recipeIdFieldWidth() {
        int rightInset = hasOldRecipeControls() ? oldRecipeControlsWidth() + 10 : 18;
        int availableWidth = formWidth() - 122 - rightInset;
        return Math.max(70, availableWidth);
    }

    private static ItemStack oldRecipeTargetStack() {
        if (type == RecipeSnippetGenerator.Type.IE_MINERAL_MIX) {
            if (oldRecipeTargetSlot >= 0 && oldRecipeTargetSlot < inputSlotCount()
                    && inputs[oldRecipeTargetSlot] != null && !inputs[oldRecipeTargetSlot].isFluid()) {
                return inputs[oldRecipeTargetSlot].itemStack();
            }
            for (int index = 0; index < inputSlotCount(); index++) {
                if (inputs[index] != null && !inputs[index].isFluid()) return inputs[index].itemStack();
            }
            return ItemStack.EMPTY;
        }
        if (oldRecipeTargetSlot >= 0 && oldRecipeTargetSlot < outputSlotCount()) {
            HoveredIngredient selected = outputs[oldRecipeTargetSlot];
            return selected != null && !selected.isFluid() ? selected.itemStack() : ItemStack.EMPTY;
        }
        for (int index = 0; index < outputSlotCount(); index++) {
            if (outputs[index] != null && !outputs[index].isFluid()) return outputs[index].itemStack();
        }
        return ItemStack.EMPTY;
    }

    private static void chooseOldRecipeTargetSlot(int index) {
        oldRecipeTargetSlot = index;
        oldRecipeIdsToRemove.clear();
        oldRecipeTargetItemId = "";
    }

    private static int mekLabelWidth(Font font) {
        int labelWidth = 104;
        for (MekFieldRow field : mekFieldRows()) {
            labelWidth = Math.max(labelWidth, font.width(PlayerText.tr(field.label())) + 6);
        }
        return Math.min(labelWidth, 150);
    }

    private static void drawMekFields(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        List<MekFieldRow> rows = mekFieldRows();
        int x = left + 18;
        int labelWidth = mekLabelWidth(font);
        int right = left + formWidth() - 18;
        int amountX = right - 58;
        int idX = x + labelWidth;
        int idWidth = Math.max(100, amountX - idX - 14);
        for (int row = 0; row < rows.size(); row++) {
            MekFieldRow field = rows.get(row);
            int y = top + 188 + row * 25;
            graphics.drawString(font, PlayerText.tr(field.label()), x, y + 6, COLOR_TEXT, false);
            if (field.idIndex() >= 0) {
                int fieldIndex = field.idIndex();
                drawEditorTextField(graphics, font, "mek:" + fieldIndex, mekFields[fieldIndex],
                        value -> mekFields[fieldIndex] = value,
                        isMekNumericField(fieldIndex) ? INTEGER_INPUT : SINGLE_LINE_INPUT,
                        idX, y, idWidth, 21, mouseX, mouseY);
                drawCentered(font, graphics, "×", amountX - 12, y + 6, 12, COLOR_SECONDARY);
            }
            int amountIndex = field.amountIndex();
            drawEditorTextField(graphics, font, "mek:" + amountIndex, mekFields[amountIndex],
                    value -> mekFields[amountIndex] = value, INTEGER_INPUT,
                    amountX, y, 58, 21, mouseX, mouseY);
        }
        if (!rows.isEmpty()) {
            String note = type == RecipeSnippetGenerator.Type.MEK_ENERGY_CONVERSION ? PlayerText.tr("能量单位为焦耳。")
                    : type == RecipeSnippetGenerator.Type.MEK_METALLURGIC_INFUSING ? PlayerText.tr("填写 Mekanism 灌注类型 ID 和灌注量。")
                    : PlayerText.tr("化学品 ID 使用 Mekanism 注册 ID；数量单位为 mB。");
            graphics.drawString(font, note, x, top + 188 + rows.size() * 25 + 2,
                    COLOR_SECONDARY, false);
        }
    }

    private static List<MekFieldRow> mekFieldRows() {
        if (AdditionalRecipeCompatibility.supports(type)) return AdditionalRecipeCompatibility.chemicals(type).stream()
                .map(c -> new MekFieldRow(c.label(), c.id(), c.amount())).toList();
        return switch (type) {
            case MEK_COMPRESSING, MEK_PURIFYING, MEK_INJECTING ->
                    List.of(new MekFieldRow(PlayerText.tr("气体输入 ID"), 0, 1));
            case MEK_METALLURGIC_INFUSING -> List.of(new MekFieldRow(PlayerText.tr("灌注类型 ID"), 0, 1));
            case MEK_CHEMICAL_INFUSING -> List.of(new MekFieldRow(PlayerText.tr("左侧化学品 ID"), 0, 1),
                    new MekFieldRow(PlayerText.tr("右侧化学品 ID"), 2, 3), new MekFieldRow(PlayerText.tr("输出化学品 ID"), 4, 5));
            case MEK_CRYSTALLIZING -> List.of(new MekFieldRow(PlayerText.tr("输入化学品 ID"), 0, 1));
            case MEK_DISSOLUTION -> List.of(new MekFieldRow(PlayerText.tr("输入气体 ID"), 0, 1),
                    new MekFieldRow(PlayerText.tr("输出气体 ID"), 4, 5));
            case MEK_ENERGY_CONVERSION -> List.of(new MekFieldRow(PlayerText.tr("能量输出（J）"), -1, 6));
            default -> List.of();
        };
    }

    private static int mekFieldAt(double mouseX, double mouseY) {
        List<MekFieldRow> rows = mekFieldRows();
        int x = left + 18;
        int labelWidth = mekLabelWidth(Minecraft.getInstance().font);
        int right = left + formWidth() - 18;
        int amountX = right - 58;
        int idX = x + labelWidth;
        int idWidth = Math.max(100, amountX - idX - 14);
        for (int row = 0; row < rows.size(); row++) {
            MekFieldRow field = rows.get(row);
            int y = top + 188 + row * 25;
            if (field.idIndex() >= 0 && inside(mouseX, mouseY, idX, y, idWidth, 21)) return field.idIndex();
            if (inside(mouseX, mouseY, amountX, y, 58, 21)) return field.amountIndex();
        }
        return -1;
    }

    private static boolean isMekNumericField(int index) {
        return index == 1 || index == 3 || index == 5 || index == 6;
    }

    private static void resetMekFields() {
        Arrays.fill(mekFields, "");
        mekFields[1] = "1";
        mekFields[3] = "1";
        mekFields[5] = "1";
        mekFieldFocused = -1;
    }

    private static String focusedValue() {
        if (idFocused) return recipeId;
        if (timeFocused) return cookingTime;
        if (loopsFocused) return assemblyLoops;
        if (matterCannonWeightFocused) return matterCannonWeight;
        if (mekFieldFocused >= 0 && mekFieldFocused < mekFields.length) return mekFields[mekFieldFocused];
        if (lycheeFieldFocused >= 0 && lycheeFieldFocused < lycheeFields.length) return lycheeFields[lycheeFieldFocused];
        if (eidolonFieldFocused >= 0 && eidolonFieldFocused < eidolonFields.length) return eidolonFields[eidolonFieldFocused];
        if (ieFieldFocused >= 0 && ieFieldFocused < ieFields.length) return ieFields[ieFieldFocused];
        return "";
    }

    private static int mekHintY() {
        return mekFieldRows().isEmpty() ? top + 219
                : top + 188 + mekFieldRows().size() * 25 + 18;
    }

    private static void drawLycheeFields(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        List<LycheeFieldRow> rows = lycheeFieldRows();
        int x = left + 18;
        int fieldX = left + 146;
        for (int row = 0; row < rows.size(); row++) {
            LycheeFieldRow field = rows.get(row);
            int y = top + 210 + row * 25;
            graphics.drawString(font, Component.translatable(field.translationKey()).getString(),
                    x, y + 6, COLOR_TEXT, false);
            int fieldWidth = field.numeric() ? formWidth() - 164 : lycheePredicateFieldWidth();
            int fieldIndex = field.index();
            drawEditorTextField(graphics, font, "lychee:" + fieldIndex, lycheeFields[fieldIndex],
                    value -> lycheeFields[fieldIndex] = value,
                    field.numeric() ? INTEGER_INPUT : SINGLE_LINE_INPUT,
                    fieldX, y, fieldWidth, 21, mouseX, mouseY);
            if (!field.numeric()) {
                String buttonText = Component.translatable("screen.kubejs_hand_copy.lychee.pick_block").getString();
                drawButton(graphics, font, lycheePredicateButtonX(), y, 66, 21, buttonText,
                        mouseX, mouseY, pickingLycheePredicate == field.index());
            }
        }
        if (!rows.isEmpty()) {
            String noteKey = type == RecipeSnippetGenerator.Type.LYCHEE_ANVIL_CRAFTING
                    ? "screen.kubejs_hand_copy.lychee.note.anvil_cost"
                    : type == RecipeSnippetGenerator.Type.LYCHEE_BLOCK_CRUSHING
                    ? "screen.kubejs_hand_copy.lychee.note.block_crushing"
                    : "screen.kubejs_hand_copy.lychee.note.block_predicate";
            String note = Component.translatable(noteKey).getString();
            graphics.drawString(font, note, x, top + 210 + rows.size() * 25 + 2, COLOR_SECONDARY, false);
        }
    }

    private static void drawEidolonFields(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        int x = left + 18;
        int fieldX = left + 146;
        int width = formWidth() - 164;
        switch (type) {
            case EIDOLON_CRUCIBLE -> {
                for (int step = 0; step < 4; step++) {
                    int y = top + 100 + step * 42;
                    int fieldIndex = 8 + step;
                    graphics.drawString(font, PlayerText.tr("搅拌 ") + (step + 1), left + 166, y + 7, COLOR_TEXT, false);
                    drawEditorTextField(graphics, font, "eidolon:" + fieldIndex, eidolonFields[fieldIndex],
                            value -> eidolonFields[fieldIndex] = value, INTEGER_INPUT,
                            left + 211, y + 1, 42, 21, mouseX, mouseY);
                }
            }
            case EIDOLON_RITUAL_BRAZIER_COMMAND -> {
                graphics.drawString(font, PlayerText.tr("仪式命令（最多 4 条）"), left + 254, top + 89, COLOR_TEXT, false);
                for (int index = 0; index < 4; index++) {
                    int y = top + 108 + index * 25;
                    int fieldIndex = 4 + index;
                    drawEditorTextField(graphics, font, "eidolon:" + fieldIndex, eidolonFields[fieldIndex],
                            value -> eidolonFields[fieldIndex] = value, SINGLE_LINE_INPUT,
                            left + 254, y, Math.max(80, formWidth() - 272), 21, mouseX, mouseY);
                }
                drawEidolonHealthField(graphics, font, left + 254, top + 220,
                        Math.max(80, formWidth() - 272), mouseX, mouseY);
            }
            case EIDOLON_RITUAL_BRAZIER_CRAFTING -> {
                drawEidolonHealthField(graphics, font, left + 254, top + 222,
                        Math.max(80, formWidth() - 272), mouseX, mouseY);
                drawButton(graphics, font, left + 254, top + 252, Math.max(80, formWidth() - 272), 22,
                        PlayerText.tr("保留试剂 NBT：") + (Boolean.parseBoolean(eidolonFields[2]) ? PlayerText.tr("开") : PlayerText.tr("关")),
                        mouseX, mouseY, false);
            }
            case EIDOLON_RITUAL_BRAZIER_LOCATION, EIDOLON_RITUAL_BRAZIER_SUMMONING -> {
                String label = type == RecipeSnippetGenerator.Type.EIDOLON_RITUAL_BRAZIER_LOCATION
                        ? PlayerText.tr("目标结构 ID") : PlayerText.tr("召唤实体 ID");
                graphics.drawString(font, label, left + 254, top + 111, COLOR_TEXT, false);
                drawEditorTextField(graphics, font, "eidolon:3", eidolonFields[3],
                        value -> eidolonFields[3] = value, SINGLE_LINE_INPUT,
                        left + 254, top + 130, Math.max(80, formWidth() - 272), 22, mouseX, mouseY);
                int healthY = type == RecipeSnippetGenerator.Type.EIDOLON_RITUAL_BRAZIER_SUMMONING ? top + 190 : top + 220;
                if (type == RecipeSnippetGenerator.Type.EIDOLON_RITUAL_BRAZIER_SUMMONING) {
                    graphics.drawString(font, PlayerText.tr("召唤数量"), left + 254, top + 166, COLOR_TEXT, false);
                    drawEditorTextField(graphics, font, "eidolon:1", eidolonFields[1],
                            value -> eidolonFields[1] = value, INTEGER_INPUT,
                            left + 324, top + 160, 74, 22, mouseX, mouseY);
                }
                drawEidolonHealthField(graphics, font, left + 254, healthY,
                        Math.max(80, formWidth() - 272), mouseX, mouseY);
            }
            default -> { }
        }
    }

    private static void drawEidolonHealthField(GuiGraphics graphics, Font font, int x, int y, int width,
                                              int mouseX, int mouseY) {
        graphics.drawString(font, PlayerText.tr("生命值要求"), x, y + 6, COLOR_TEXT, false);
        int fieldX = x + 78;
        drawEditorTextField(graphics, font, "eidolon:0", eidolonFields[0],
                value -> eidolonFields[0] = value, DECIMAL_INPUT,
                fieldX, y, Math.max(64, width - 78), 22, mouseX, mouseY);
    }

    private static int eidolonFieldAt(double mouseX, double mouseY) {
        switch (type) {
            case EIDOLON_CRUCIBLE -> {
                for (int step = 0; step < 4; step++) {
                    if (inside(mouseX, mouseY, left + 211, top + 101 + step * 42, 42, 21)) return 8 + step;
                }
            }
            case EIDOLON_RITUAL_BRAZIER_COMMAND -> {
                for (int index = 0; index < 4; index++) {
                    if (inside(mouseX, mouseY, left + 254, top + 108 + index * 25,
                            Math.max(80, formWidth() - 272), 21)) return 4 + index;
                }
                if (eidolonHealthFieldAt(mouseX, mouseY, left + 254, top + 220,
                        Math.max(80, formWidth() - 272))) return 0;
            }
            case EIDOLON_RITUAL_BRAZIER_CRAFTING -> {
                if (eidolonHealthFieldAt(mouseX, mouseY, left + 254, top + 222,
                        Math.max(80, formWidth() - 272))) return 0;
            }
            case EIDOLON_RITUAL_BRAZIER_LOCATION -> {
                if (inside(mouseX, mouseY, left + 254, top + 130, Math.max(80, formWidth() - 272), 22)) return 3;
                if (eidolonHealthFieldAt(mouseX, mouseY, left + 254, top + 220,
                        Math.max(80, formWidth() - 272))) return 0;
            }
            case EIDOLON_RITUAL_BRAZIER_SUMMONING -> {
                if (inside(mouseX, mouseY, left + 254, top + 130, Math.max(80, formWidth() - 272), 22)) return 3;
                if (inside(mouseX, mouseY, left + 324, top + 160, 74, 22)) return 1;
                if (eidolonHealthFieldAt(mouseX, mouseY, left + 254, top + 190,
                        Math.max(80, formWidth() - 272))) return 0;
            }
            default -> { }
        }
        return -1;
    }

    private static boolean eidolonHealthFieldAt(double mouseX, double mouseY, int x, int y, int width) {
        return inside(mouseX, mouseY, x + 78, y, Math.max(64, width - 78), 22);
    }

    private static boolean eidolonKeepNbtButtonAt(double mouseX, double mouseY) {
        return type == RecipeSnippetGenerator.Type.EIDOLON_RITUAL_BRAZIER_CRAFTING
                && inside(mouseX, mouseY, left + 254, top + 252, Math.max(80, formWidth() - 272), 22);
    }

    private static void drawAdditionalFields(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (!AdditionalRecipeCompatibility.chemicals(type).isEmpty()) drawMekFields(graphics, font, mouseX, mouseY);
        var parameters = AdditionalRecipeCompatibility.parameters(type);
        int width = (formWidth() - 46) / 2;
        for (int row = 0; row < parameters.size(); row++) {
            var parameter = parameters.get(row);
            int x = left + 18 + row % 2 * (width + 10);
            int y = top + AdditionalRecipeCompatibility.fieldTop(type) + row / 2 * 44;
            graphics.drawString(font, clipped(font, PlayerText.tr(parameter.label()), width), x, y, COLOR_TEXT, false);
            int index = parameter.index();
            drawEditorTextField(graphics, font, "ie:" + index, ieFields[index], value -> ieFields[index] = value,
                    parameter.numeric() ? DECIMAL_INPUT : SINGLE_LINE_INPUT, x, y + 14, width, 22, mouseX, mouseY);
        }
    }

    private static void drawAdditionalGrid(GuiGraphics graphics, Font font) {
        if (LtxRecipeCompatibility.supports(type)) {
            drawLtxGrid(graphics, font);
            return;
        }
        if (Ae2csRecipeCompatibility.special(type)) {
            graphics.drawString(font, PlayerText.tr("固定特殊合成：作用由 AE2 Crystal Science 定义，不需要输入/输出槽。"),
                    left + 18, top + 108, COLOR_SECONDARY, false);
            graphics.drawString(font, PlayerText.tr("合成分类可填 building / redstone / equipment / misc。"),
                    left + 18, top + 124, COLOR_SECONDARY, false);
            return;
        }
        if (type == RecipeSnippetGenerator.Type.BOTANIA_ELVEN_TRADE_LEXICON) {
            graphics.drawString(font, PlayerText.tr("固定特殊合成：精灵交易辞典，不需要输入/输出槽。"),
                    left + 18, top + 108, COLOR_SECONDARY, false);
            return;
        }
        if (type == RecipeSnippetGenerator.Type.EXTENDED_RAINBOWABLE_DYE) {
            graphics.drawString(font, PlayerText.tr("固定特殊配方：作用由扩展现代工业化定义，不需要配置输入和产物。"), left + 18, top + 108, COLOR_SECONDARY, false);
            return;
        }
        graphics.drawString(font, PlayerText.tr("输入"), left + 18, top + 76, COLOR_TEXT, false);
        graphics.drawString(font, outputSlotCount() == 0 ? PlayerText.tr("加工参数 / 化学品见下方") : PlayerText.tr("输出"),
                left + formWidth() - (outputSlotCount() == 0 ? 152 : 48), top + 76, COLOR_TEXT, false);
        if (inputSlotCount() == 17 && type == RecipeSnippetGenerator.Type.EIDOLON_RITUAL_BRAZIER) {
            graphics.drawString(font, PlayerText.tr("试剂"), left + 24, top + 126, COLOR_SECONDARY, false);
            graphics.drawString(font, PlayerText.tr("台座物品（最多 8 项）"), left + 82, top + 108, COLOR_SECONDARY, false);
            graphics.drawString(font, PlayerText.tr("焦点物品（最多 8 项）"), left + 82, top + 192, COLOR_SECONDARY, false);
        }
        for (boolean output : new boolean[]{false, true}) {
            int count = output ? outputSlotCount() : inputSlotCount();
            int size = output ? outputSlotSize() : inputSlotSize();
            for (int index = 0; index < count; index++) {
                int x = output ? outputSlotX(index) : inputSlotX(index);
                int y = output ? outputSlotY(index) : inputSlotY(index);
                drawSlot(graphics, x, y, size, size, (output ? pickingOutput : pickingInput) == index);
                HoveredIngredient ingredient = output ? outputs[index] : inputs[index];
                drawIngredient(graphics, font, ingredient, x, y, size, output ? outputChances[index] : 1);
                if (ingredient == null && isFluidSlot(output, index)) drawCentered(font, graphics, PlayerText.tr("液"), x, y + size / 2 - 4, size, COLOR_ACCENT);
            }
        }
        if (inputSlotCount() > 0 && outputSlotCount() > 0) drawCentered(font, graphics, "→", inputOutputArrowX() - 6, top + 156, 12, COLOR_TEXT);
        if (type == RecipeSnippetGenerator.Type.BOTANIA_PETAL_APOTHECARY) {
            graphics.drawString(font, PlayerText.tr("试剂 →"), left + 56, top + 170, COLOR_SECONDARY, false);
        }
    }

    private static void drawLtxGrid(GuiGraphics graphics, Font font) {
        var limits = LtxRecipeCompatibility.limits(type);
        graphics.drawString(font, PlayerText.tr("输入"), left + 18, top + 76, COLOR_TEXT, false);
        graphics.drawString(font, PlayerText.tr("输出"), left + formWidth() - 48, top + 76, COLOR_TEXT, false);
        if (limits.maxItemsIn() > 0) {
            graphics.drawString(font, PlayerText.tr("物品"), left + 24, top + 92, COLOR_SECONDARY, false);
        }
        if (limits.maxFluidsIn() > 0) {
            graphics.drawString(font, PlayerText.tr("流体"), left + 24,
                    top + 108 + LtxRecipeCompatibility.itemInputRows(type) * 32 - 2, COLOR_SECONDARY, false);
        }
        for (boolean output : new boolean[]{false, true}) {
            int count = output ? outputSlotCount() : inputSlotCount();
            int size = output ? outputSlotSize() : inputSlotSize();
            for (int index = 0; index < count; index++) {
                int x = output ? outputSlotX(index) : inputSlotX(index);
                int y = output ? outputSlotY(index) : inputSlotY(index);
                drawSlot(graphics, x, y, size, size, (output ? pickingOutput : pickingInput) == index);
                HoveredIngredient ingredient = output ? outputs[index] : inputs[index];
                double chance = output ? outputChances[index] : miInputChances[index];
                drawIngredient(graphics, font, ingredient, x, y, size, chance);
                if (ingredient == null && isFluidSlot(output, index)) {
                    drawCentered(font, graphics, PlayerText.tr("液"), x, y + size / 2 - 4, size, COLOR_ACCENT);
                }
            }
        }
        if (inputSlotCount() > 0 && outputSlotCount() > 0) {
            drawCentered(font, graphics, "→", inputOutputArrowX() - 6, top + 156, 12, COLOR_TEXT);
        }
    }

    private static void drawDieselFields(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (DieselRecipeCompatibility.heat(type)) {
            graphics.drawString(font, PlayerText.tr("加工时间（刻）"), left + 18, top + 214, COLOR_TEXT, false);
            drawEditorTextField(graphics, font, "cooking_time", cookingTime, value -> cookingTime = value,
                    INTEGER_INPUT, left + 106, top + 208, 76, 22, mouseX, mouseY);
        }
        if (DieselRecipeCompatibility.mold(type)) {
            int y = top + (DieselRecipeCompatibility.heat(type) ? 235 : 208);
            drawMiField(graphics, font, PlayerText.tr("模具 ID"), 0, ieFields[0], SINGLE_LINE_INPUT,
                    left + 18, y, Math.max(170, formWidth() - (DieselRecipeCompatibility.heat(type) ? 190 : 36)), mouseX, mouseY);
        }
    }

    private static void drawIeFields(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        List<IeFieldRow> rows = ieFieldRows();
        if (isPneumaticType()) {
            int gap = 8;
            int groupWidth = Math.max(145, (formWidth() - 46) / 2);
            for (int row = 0; row < rows.size(); row++) {
                IeFieldRow field = rows.get(row);
                int column = row % 2;
                int line = row / 2;
                int x = left + 18 + column * (groupWidth + gap);
                int y = top + 208 + line * 26;
                String label = Component.translatable(field.translationKey()).getString();
                int labelWidth = Math.min(94, Math.max(50, font.width(label) + 3));
                int fieldX = x + labelWidth + 4;
                int fieldWidth = Math.max(52, groupWidth - labelWidth - 4);
                int fieldIndex = field.index();
                drawEditorTextField(graphics, font, "ie:" + fieldIndex, ieFields[fieldIndex],
                        value -> ieFields[fieldIndex] = value,
                        isIeNumericField(fieldIndex) ? isIeDecimalField(fieldIndex) ? DECIMAL_INPUT : INTEGER_INPUT
                                : SINGLE_LINE_INPUT,
                        fieldX, y, fieldWidth, 21, mouseX, mouseY);
                graphics.drawString(font, clipped(font, label, labelWidth), x, y + 6, COLOR_TEXT, false);
            }
            return;
        }
        int labelX = left + 18;
        int fieldX = left + 176;
        int fieldWidth = Math.max(100, formWidth() - 194);
        for (int row = 0; row < rows.size(); row++) {
            IeFieldRow field = rows.get(row);
            int y = top + 208 + row * 24;
            graphics.drawString(font, Component.translatable(field.translationKey()).getString(),
                    labelX, y + 6, COLOR_TEXT, false);
            int fieldIndex = field.index();
            drawEditorTextField(graphics, font, "ie:" + fieldIndex, ieFields[fieldIndex],
                    value -> ieFields[fieldIndex] = value,
                    isIeNumericField(fieldIndex) ? isIeDecimalField(fieldIndex) ? DECIMAL_INPUT : INTEGER_INPUT
                            : SINGLE_LINE_INPUT,
                    fieldX, y, fieldWidth, 21, mouseX, mouseY);
        }
    }

    private static void drawMIMachineFields(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (MiAddRecipeCompatibility.supports(type)) { drawMiAddFields(graphics, font, mouseX, mouseY); return; }
        int gap = 10;
        int columnWidth = Math.max(120, (formWidth() - 38) / 2);
        int firstX = left + 16;
        int secondX = firstX + columnWidth + gap;
        int row0 = top + machineSlotLayout().fieldsY();
        int row1 = row0 + 27;
        int row2 = row0 + 54;
        int row3 = row0 + 81;
        drawMiField(graphics, font, Component.translatable("screen.kubejs_hand_copy.mi.eu").getString(),
                0, ieFields[0], INTEGER_INPUT, firstX, row0, columnWidth, mouseX, mouseY);
        drawEditorTextField(graphics, font, "cooking_time", cookingTime, value -> cookingTime = value,
                INTEGER_INPUT, secondX + 92, row0, Math.max(45, columnWidth - 92), 20, mouseX, mouseY);
        graphics.drawString(font, Component.translatable("screen.kubejs_hand_copy.mi.duration").getString(),
                secondX, row0 + 5, COLOR_TEXT, false);
        drawMiField(graphics, font, Component.translatable("screen.kubejs_hand_copy.mi.dimension").getString(),
                1, ieFields[1], SINGLE_LINE_INPUT, firstX, row1, columnWidth, mouseX, mouseY);
        drawMiField(graphics, font, Component.translatable("screen.kubejs_hand_copy.mi.biome").getString(),
                2, ieFields[2], SINGLE_LINE_INPUT, secondX, row1, columnWidth, mouseX, mouseY);
        drawMiField(graphics, font, Component.translatable("screen.kubejs_hand_copy.mi.biome_tag").getString(),
                3, ieFields[3], SINGLE_LINE_INPUT, firstX, row2, columnWidth, mouseX, mouseY);
        drawMiField(graphics, font, Component.translatable("screen.kubejs_hand_copy.mi.adjacent_block").getString(),
                4, ieFields[4], SINGLE_LINE_INPUT, secondX, row2, columnWidth, mouseX, mouseY);
        drawMiField(graphics, font, Component.translatable("screen.kubejs_hand_copy.mi.adjacent_position").getString(),
                5, ieFields[5], SINGLE_LINE_INPUT, firstX, row3, columnWidth, mouseX, mouseY);
    }

    private static void drawMiField(GuiGraphics graphics, Font font, String label, int index, String value,
                                    Predicate<String> filter, int x, int y, int groupWidth,
                                    int mouseX, int mouseY) {
        int labelWidth = Math.min(88, Math.max(52, font.width(label) + 2));
        int fieldX = x + labelWidth + 4;
        int fieldWidth = Math.max(48, groupWidth - labelWidth - 4);
        graphics.drawString(font, clipped(font, label, labelWidth), x, y + 5, COLOR_TEXT, false);
        drawEditorTextField(graphics, font, "ie:" + index, value, updated -> ieFields[index] = updated,
                filter, fieldX, y, fieldWidth, 20, mouseX, mouseY);
        if (index == 5 && inside(mouseX, mouseY, x, y, groupWidth, 20)) {
            LdlibUiStyle.drawTooltip(graphics, font,
                    Component.translatable("screen.kubejs_hand_copy.mi.adjacent_position.hint"),
                    mouseX, mouseY, left, top, panelWidth, panelHeight);
        }
    }

    private static List<IeFieldRow> ieFieldRows() {
        if (isPneumaticType()) return switch (type) {
            case PNEUMATIC_PRESSURE_CHAMBER -> List.of(new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.pressure", 0, true));
            case PNEUMATIC_EXPLOSION_CRAFTING -> List.of(new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.loss_rate", 1, true));
            case PNEUMATIC_FLUID_MIXER -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.pressure", 0, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.time", 2, true));
            case PNEUMATIC_REFINERY -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.min_temperature", 3, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.max_temperature", 4, true));
            case PNEUMATIC_THERMO_PLANT -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.min_temperature", 3, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.max_temperature", 4, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.pressure", 0, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.speed", 6, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.air_use_multiplier", 7, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.exothermic", 8, false));
            case PNEUMATIC_HEAT_FRAME_COOLING -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.temperature", 5, true));
            case PNEUMATIC_AMADRON -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.offer_id", 9, false),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.level", 10, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.static", 11, false),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.villager_trade", 12, false),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.max_stock", 13, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.in_stock", 14, true));
            case PNEUMATIC_FUEL_QUALITY -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.air_per_bucket", 15, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.burn_rate", 16, true));
            case PNEUMATIC_HEAT_PROPERTIES -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.temperature", 5, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.thermal_resistance", 17, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.heat_capacity", 18, true),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.transforms", 19, false),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.predicates", 20, false),
                    new IeFieldRow("screen.kubejs_hand_copy.pneumatic.field.description", 21, false));
            default -> List.of();
        };
        return switch (type) {
            case IE_ALLOY -> List.of(new IeFieldRow("screen.kubejs_hand_copy.ie.field.time", 0, true));
            case IE_ARC_FURNACE -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.time", 0, true),
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.energy", 1, true));
            case IE_BLAST_FURNACE_FUEL -> List.of(new IeFieldRow("screen.kubejs_hand_copy.ie.field.burn_time", 0, true));
            case IE_BLAST_FURNACE -> List.of(new IeFieldRow("screen.kubejs_hand_copy.ie.field.time", 0, true));
            case IE_BLUEPRINT -> List.of(new IeFieldRow("screen.kubejs_hand_copy.ie.field.blueprint_category", 2, false));
            case IE_BOTTLING_MACHINE -> List.of();
            case IE_CLOCHE -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.time", 0, true),
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.cloche_render", 2, false));
            case IE_COKE_OVEN -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.time", 0, true),
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.creosote", 1, true));
            case IE_CRUSHER, IE_FERMENTER, IE_METAL_PRESS, IE_MIXER,
                    IE_REFINERY, IE_SAWMILL, IE_SQUEEZER ->
                    List.of(new IeFieldRow("screen.kubejs_hand_copy.ie.field.energy", 0, true));
            case IE_FERTILIZER -> List.of(new IeFieldRow("screen.kubejs_hand_copy.ie.field.growth", 0, true));
            case IE_GENERATOR_FUEL -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.burn_time", 0, true),
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.fluid_tag", 2, false));
            case IE_MINERAL_MIX -> List.of(
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.mineral_weight", 0, true),
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.fail_chance", 1, true),
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.biomes", 2, false),
                    new IeFieldRow("screen.kubejs_hand_copy.ie.field.background", 3, false));
            default -> List.of();
        };
    }

    private static int ieFieldAt(double mouseX, double mouseY) {
        if (AdditionalRecipeCompatibility.supports(type)) {
            for (var parameter : AdditionalRecipeCompatibility.parameters(type)) {
                EditBox box = editorTextFields.get("ie:" + parameter.index());
                if (box != null && box.isMouseOver(mouseX, mouseY)) return parameter.index();
            }
            return -1;
        }
        if (DieselRecipeCompatibility.supports(type)) {
            EditBox box = editorTextFields.get("ie:0");
            return DieselRecipeCompatibility.mold(type) && box != null && box.isMouseOver(mouseX, mouseY) ? 0 : -1;
        }
        if (MiAddRecipeCompatibility.supports(type)) {
            for (int index = 0; index < 3; index++) {
                EditBox box = editorTextFields.get("ie:" + index);
                if (box != null && box.isMouseOver(mouseX, mouseY)) return index;
            }
            return -1;
        }
        if (isPneumaticType()) {
            int gap = 8;
            int groupWidth = Math.max(145, (formWidth() - 46) / 2);
            List<IeFieldRow> rows = ieFieldRows();
            for (int row = 0; row < rows.size(); row++) {
                int column = row % 2;
                int line = row / 2;
                int x = left + 18 + column * (groupWidth + gap);
                int y = top + 208 + line * 26;
                IeFieldRow field = rows.get(row);
                int labelWidth = Math.min(94, Math.max(50, Minecraft.getInstance().font.width(
                        Component.translatable(field.translationKey()).getString()) + 3));
                int fieldX = x + labelWidth + 4;
                int fieldWidth = Math.max(52, groupWidth - labelWidth - 4);
                if (inside(mouseX, mouseY, fieldX, y, fieldWidth, 21)) return field.index();
            }
            return -1;
        }
        if (isMIMachineType()) {
            for (int index = 0; index < 6; index++) {
                EditBox box = editorTextFields.get("ie:" + index);
                if (box != null && box.isMouseOver(mouseX, mouseY)) return index;
            }
            return -1;
        }
        int fieldX = left + 176;
        int fieldWidth = Math.max(100, formWidth() - 194);
        List<IeFieldRow> rows = ieFieldRows();
        for (int row = 0; row < rows.size(); row++) {
            IeFieldRow field = rows.get(row);
            if (inside(mouseX, mouseY, fieldX, top + 208 + row * 24, fieldWidth, 21)) return field.index();
        }
        return -1;
    }

    private static int ieHintY() {
        if (isPneumaticType()) return top + 208 + ((ieFieldRows().size() + 1) / 2) * 26 + 12;
        return top + 208 + ieFieldRows().size() * 24 + 12;
    }

    private static String pneumaticInputLabel() {
        String suffix = type.name().substring("PNEUMATIC_".length()).toLowerCase(Locale.ROOT);
        return Component.translatable("screen.kubejs_hand_copy.pneumatic.input." + suffix).getString();
    }

    private static String pneumaticOutputLabel() {
        return switch (type) {
            case PNEUMATIC_FLUID_MIXER -> Component.translatable("screen.kubejs_hand_copy.pneumatic.output.fluid_mixer").getString();
            case PNEUMATIC_THERMO_PLANT -> Component.translatable("screen.kubejs_hand_copy.pneumatic.output.thermo_plant").getString();
            default -> Component.translatable("screen.kubejs_hand_copy.pneumatic.output").getString();
        };
    }

    private static String[] pneumaticInputSlotLabels() {
        return switch (type) {
            case PNEUMATIC_FLUID_MIXER -> new String[]{
                    Component.translatable("screen.kubejs_hand_copy.pneumatic.input.fluid_one").getString(),
                    Component.translatable("screen.kubejs_hand_copy.pneumatic.input.fluid_two").getString()};
            case PNEUMATIC_THERMO_PLANT -> new String[]{
                    Component.translatable("screen.kubejs_hand_copy.pneumatic.input.fluid_optional").getString(),
                    Component.translatable("screen.kubejs_hand_copy.pneumatic.input.item_optional").getString()};
            default -> new String[]{PlayerText.tr("输入"), PlayerText.tr("额外输入")};
        };
    }

    private static void drawPneumaticTradeKindButtons(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (type == RecipeSnippetGenerator.Type.PNEUMATIC_HEAT_FRAME_COOLING) {
            int y = top + 178;
            String kind = Component.translatable(Boolean.parseBoolean(ieFields[22])
                    ? "screen.kubejs_hand_copy.pneumatic.kind.fluid"
                    : "screen.kubejs_hand_copy.pneumatic.kind.item").getString();
            drawButton(graphics, font, left + 18, y, 148, 22,
                    Component.translatable("screen.kubejs_hand_copy.pneumatic.trade_input", kind).getString(),
                    mouseX, mouseY, true);
            return;
        }
        if (type != RecipeSnippetGenerator.Type.PNEUMATIC_AMADRON) return;
        int y = top + 178;
        String inputKind = Component.translatable(Boolean.parseBoolean(ieFields[22])
                ? "screen.kubejs_hand_copy.pneumatic.kind.fluid"
                : "screen.kubejs_hand_copy.pneumatic.kind.item").getString();
        String outputKind = Component.translatable(Boolean.parseBoolean(ieFields[23])
                ? "screen.kubejs_hand_copy.pneumatic.kind.fluid"
                : "screen.kubejs_hand_copy.pneumatic.kind.item").getString();
        drawButton(graphics, font, left + 18, y, 148, 22,
                Component.translatable("screen.kubejs_hand_copy.pneumatic.trade_input", inputKind).getString(),
                mouseX, mouseY, true);
        drawButton(graphics, font, left + 176, y, 148, 22,
                Component.translatable("screen.kubejs_hand_copy.pneumatic.trade_output", outputKind).getString(),
                mouseX, mouseY, true);
    }

    private static int pneumaticTradeKindButtonAt(double mouseX, double mouseY) {
        if (type != RecipeSnippetGenerator.Type.PNEUMATIC_AMADRON
                && type != RecipeSnippetGenerator.Type.PNEUMATIC_HEAT_FRAME_COOLING) return -1;
        int y = top + 178;
        if (inside(mouseX, mouseY, left + 18, y, 148, 22)) return 22;
        if (type == RecipeSnippetGenerator.Type.PNEUMATIC_HEAT_FRAME_COOLING) return -1;
        if (inside(mouseX, mouseY, left + 176, y, 148, 22)) return 23;
        return -1;
    }

    private static void drawIeInputLabels(GuiGraphics graphics, Font font) {
        switch (type) {
            case IE_ARC_FURNACE -> {
                graphics.drawString(font, PlayerText.tr("主输入"), left + 22, top + 111, COLOR_SECONDARY, false);
                graphics.drawString(font, PlayerText.tr("辅料（最多 6 项）"), left + 78, top + 83, COLOR_SECONDARY, false);
            }
            case IE_BLUEPRINT -> graphics.drawString(font, PlayerText.tr("蓝图材料（最多 9 项）"), left + 22, top + 83, COLOR_SECONDARY, false);
            case IE_BOTTLING_MACHINE -> {
                graphics.drawString(font, PlayerText.tr("流体"), left + 25, top + 113, COLOR_ACCENT, false);
                graphics.drawString(font, PlayerText.tr("物品输入"), left + 90, top + 83, COLOR_SECONDARY, false);
            }
            case IE_CLOCHE -> {
                graphics.drawString(font, PlayerText.tr("种子"), left + 22, top + 111, COLOR_SECONDARY, false);
                graphics.drawString(font, PlayerText.tr("土壤"), left + 68, top + 111, COLOR_SECONDARY, false);
                graphics.drawString(font, PlayerText.tr("水"), left + 114, top + 111, COLOR_ACCENT, false);
            }
            case IE_GENERATOR_FUEL -> graphics.drawString(font, PlayerText.tr("流体燃料"), left + 24, top + 111, COLOR_ACCENT, false);
            case IE_MINERAL_MIX -> {
                graphics.drawString(font, PlayerText.tr("矿石结果"), left + 24, top + 83, COLOR_SECONDARY, false);
                graphics.drawString(font, PlayerText.tr("副产物"), left + 138, top + 83, COLOR_SECONDARY, false);
            }
            case IE_MIXER -> {
                graphics.drawString(font, PlayerText.tr("流体输入"), left + 20, top + 111, COLOR_ACCENT, false);
                graphics.drawString(font, PlayerText.tr("物品输入"), left + 74, top + 83, COLOR_SECONDARY, false);
            }
            case IE_REFINERY -> {
                graphics.drawString(font, PlayerText.tr("流体 A"), left + 19, top + 111, COLOR_ACCENT, false);
                graphics.drawString(font, PlayerText.tr("催化剂"), left + 63, top + 111, COLOR_SECONDARY, false);
                graphics.drawString(font, PlayerText.tr("流体 B"), left + 107, top + 111, COLOR_ACCENT, false);
            }
            default -> { }
        }
    }

    private static String ieInputLabel() {
        return switch (type) {
            case IE_ARC_FURNACE -> PlayerText.tr("输入（主原料 + 辅料）");
            case IE_BLUEPRINT -> PlayerText.tr("输入（蓝图材料）");
            case IE_BOTTLING_MACHINE -> PlayerText.tr("输入（物品 + 流体）");
            case IE_CLOCHE -> PlayerText.tr("输入（种子 / 土壤 / 可选流体）");
            case IE_GENERATOR_FUEL -> PlayerText.tr("输入（流体燃料，可选流体标签）");
            case IE_MINERAL_MIX -> PlayerText.tr("矿脉结果与副产物");
            case IE_MIXER -> PlayerText.tr("输入（流体 + 物品）");
            case IE_REFINERY -> PlayerText.tr("输入（最多 2 种流体 + 催化剂）");
            default -> PlayerText.tr("输入（物品）");
        };
    }

    private static void resetIeFields() {
        Arrays.fill(ieFields, "");
        switch (type) {
            case IE_ALLOY, IE_BLAST_FURNACE -> ieFields[0] = "200";
            case IE_ARC_FURNACE -> { ieFields[0] = "200"; ieFields[1] = "1000"; }
            case IE_BLAST_FURNACE_FUEL, IE_GENERATOR_FUEL -> ieFields[0] = "1200";
            case IE_BLUEPRINT -> ieFields[2] = "components";
            case IE_CLOCHE -> { ieFields[0] = "800"; ieFields[2] = "{\"type\":\"immersiveengineering:crop\",\"block\":\"minecraft:wheat\"}"; }
            case IE_COKE_OVEN -> { ieFields[0] = "1000"; ieFields[1] = "500"; }
            case IE_CRUSHER -> ieFields[0] = "3200";
            case IE_FERMENTER, IE_SQUEEZER -> ieFields[0] = "6400";
            case IE_FERTILIZER -> ieFields[0] = "1.5";
            case IE_METAL_PRESS -> ieFields[0] = "2400";
            case IE_MINERAL_MIX -> { ieFields[0] = "30"; ieFields[1] = "0.1"; ieFields[3] = "Blocks.STONE"; }
            case IE_MIXER -> ieFields[0] = "1500";
            case IE_REFINERY -> ieFields[0] = "2000";
            case IE_SAWMILL -> ieFields[0] = "1000";
            default -> { }
        }
        ieFieldFocused = -1;
    }

    private static boolean isIeNumericField(int index) {
        return ieFieldRows().stream().anyMatch(field -> field.index() == index && field.numeric());
    }

    private static boolean isIeDecimalField(int index) {
        return isPneumaticType() && switch (type) {
                    case PNEUMATIC_PRESSURE_CHAMBER, PNEUMATIC_FLUID_MIXER -> index == 0;
                    case PNEUMATIC_THERMO_PLANT -> index == 0 || index == 6 || index == 7;
                    case PNEUMATIC_FUEL_QUALITY -> index == 16;
                    case PNEUMATIC_HEAT_PROPERTIES -> index == 17 || index == 18;
                    default -> false;
                }
                || type == RecipeSnippetGenerator.Type.IE_FERTILIZER && index == 0
                || type == RecipeSnippetGenerator.Type.IE_MINERAL_MIX && index == 1;
    }

    private static void resetPneumaticFields() {
        Arrays.fill(ieFields, "");
        switch (type) {
            case PNEUMATIC_PRESSURE_CHAMBER -> ieFields[0] = "2.5";
            case PNEUMATIC_EXPLOSION_CRAFTING -> ieFields[1] = "20";
            case PNEUMATIC_FLUID_MIXER -> { ieFields[0] = "2.0"; ieFields[2] = "300"; }
            case PNEUMATIC_REFINERY -> ieFields[3] = "373";
            case PNEUMATIC_HEAT_FRAME_COOLING -> { ieFields[5] = "273"; ieFields[22] = "true"; }
            case PNEUMATIC_AMADRON -> {
                ieFields[10] = "0";
                ieFields[22] = "false";
                ieFields[23] = "false";
            }
            case PNEUMATIC_FUEL_QUALITY -> ieFields[15] = "500000";
            case PNEUMATIC_HEAT_PROPERTIES -> ieFields[5] = "900";
            default -> { }
        }
        ieFieldFocused = -1;
    }

    private static int eidolonHintY() {
        if (type == RecipeSnippetGenerator.Type.EIDOLON_CRUCIBLE) return top + 292;
        if (type == RecipeSnippetGenerator.Type.EIDOLON_WORKTABLE) return top + 246;
        return type == RecipeSnippetGenerator.Type.EIDOLON_WORKTABLE
                || type == RecipeSnippetGenerator.Type.EIDOLON_ATHAME_FORAGING ? top + 215 : top + 278;
    }

    private static void resetEidolonFields() {
        Arrays.fill(eidolonFields, "");
        eidolonFields[0] = "0";
        eidolonFields[1] = "1";
        eidolonFields[2] = "false";
        for (int step = 0; step < 4; step++) eidolonFields[8 + step] = "0";
        eidolonFieldFocused = -1;
    }

    private static boolean isEidolonNumericField(int index) {
        return index == 0 || index == 1 || index >= 8;
    }

    private static List<LycheeFieldRow> lycheeFieldRows() {
        return switch (type) {
            case LYCHEE_BLOCK_CLICKING, LYCHEE_BLOCK_INTERACTING, LYCHEE_ITEM_INSIDE ->
                    List.of(new LycheeFieldRow("screen.kubejs_hand_copy.lychee.field.trigger_block", 0, false));
            case LYCHEE_BLOCK_CRUSHING -> List.of(
                    new LycheeFieldRow("screen.kubejs_hand_copy.lychee.field.falling_block", 0, false),
                    new LycheeFieldRow("screen.kubejs_hand_copy.lychee.field.landing_block", 1, false));
            case LYCHEE_BLOCK_EXPLODING, LYCHEE_RANDOM_BLOCK_TICKING ->
                    List.of(new LycheeFieldRow("screen.kubejs_hand_copy.lychee.field.target_block", 0, false));
            case LYCHEE_DRIPSTONE_DRIPPING -> List.of(
                    new LycheeFieldRow("screen.kubejs_hand_copy.lychee.field.source_block", 0, false),
                    new LycheeFieldRow("screen.kubejs_hand_copy.lychee.field.target_block", 1, false));
            case LYCHEE_ANVIL_CRAFTING -> List.of(
                    new LycheeFieldRow("screen.kubejs_hand_copy.lychee.field.level_cost", 2, true),
                    new LycheeFieldRow("screen.kubejs_hand_copy.lychee.field.material_cost", 3, true));
            default -> List.of();
        };
    }

    private static int lycheeFieldAt(double mouseX, double mouseY) {
        int fieldX = left + 146;
        List<LycheeFieldRow> rows = lycheeFieldRows();
        for (int row = 0; row < rows.size(); row++) {
            LycheeFieldRow field = rows.get(row);
            int y = top + 210 + row * 25;
            int fieldWidth = field.numeric() ? formWidth() - 164 : lycheePredicateFieldWidth();
            if (inside(mouseX, mouseY, fieldX, y, fieldWidth, 21)) return field.index();
        }
        return -1;
    }

    private static int lycheePredicateButtonAt(double mouseX, double mouseY) {
        List<LycheeFieldRow> rows = lycheeFieldRows();
        for (int row = 0; row < rows.size(); row++) {
            LycheeFieldRow field = rows.get(row);
            int y = top + 210 + row * 25;
            if (!field.numeric() && inside(mouseX, mouseY, lycheePredicateButtonX(), y, 66, 21)) {
                return field.index();
            }
        }
        return -1;
    }

    private static int lycheePredicateButtonX() {
        return left + formWidth() - 84;
    }

    private static int lycheePredicateFieldWidth() {
        return lycheePredicateButtonX() - (left + 146) - 4;
    }

    private static boolean hasLycheePredicateFields() {
        return lycheeFieldRows().stream().anyMatch(field -> !field.numeric());
    }

    private static int lycheeHintY() {
        return lycheeFieldRows().isEmpty() ? top + 219
                : top + 210 + lycheeFieldRows().size() * 25 + 16;
    }

    private static void resetLycheeFields() {
        Arrays.fill(lycheeFields, "");
        lycheeFields[2] = "1";
        lycheeFields[3] = "1";
        lycheeFieldFocused = -1;
    }

    private static boolean isLycheeNumericField(int index) {
        return index == 2 || index == 3;
    }

    private static boolean isLycheeType() {
        return type.name().startsWith("LYCHEE_");
    }

    private static boolean isLycheePostType() {
        return switch (type) {
            case LYCHEE_BLOCK_CLICKING, LYCHEE_BLOCK_CRUSHING, LYCHEE_BLOCK_EXPLODING,
                    LYCHEE_BLOCK_INTERACTING, LYCHEE_DRIPSTONE_DRIPPING, LYCHEE_ITEM_BURNING,
                    LYCHEE_ITEM_EXPLODING, LYCHEE_ITEM_INSIDE, LYCHEE_LIGHTNING_CHANNELING,
                    LYCHEE_RANDOM_BLOCK_TICKING -> true;
            default -> false;
        };
    }

    private static void drawRecipeGrid(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (AdditionalRecipeCompatibility.supports(type)) { drawAdditionalGrid(graphics, font); return; }
        if (isMIMachineType()) {
            drawMIMachineGrid(graphics, font, mouseX, mouseY);
            return;
        }
        InputLayout layout = inputLayout();
        int inputCount = inputSlotCount();
        String inputLabel = DieselRecipeCompatibility.supports(type) ? (DieselRecipeCompatibility.basin(type) ? PlayerText.tr("输入（物品总数 ≤9，流体 ≤2 种）") : DieselRecipeCompatibility.fluidInputs(type) > 0 ? PlayerText.tr("输入（流体）") : PlayerText.tr("输入（物品）")) : isIeType() ? ieInputLabel() : isPneumaticType() ? pneumaticInputLabel() : isLycheeType() ? switch (type) {
            case LYCHEE_ANVIL_CRAFTING -> Component.translatable("screen.kubejs_hand_copy.lychee.input.anvil").getString();
            case LYCHEE_ITEM_BURNING -> Component.translatable("screen.kubejs_hand_copy.lychee.input.burning").getString();
            case LYCHEE_BLOCK_CRUSHING -> Component.translatable("screen.kubejs_hand_copy.lychee.input.crushing").getString();
            case LYCHEE_BLOCK_EXPLODING, LYCHEE_DRIPSTONE_DRIPPING, LYCHEE_RANDOM_BLOCK_TICKING ->
                    Component.translatable("screen.kubejs_hand_copy.lychee.input.trigger").getString();
            default -> Component.translatable("screen.kubejs_hand_copy.lychee.input.unsorted").getString();
        } : isEidolonType() ? switch (type) {
            case EIDOLON_CRUCIBLE -> PlayerText.tr("坩埚步骤输入（最多 4 步）");
            case EIDOLON_ATHAME_FORAGING -> PlayerText.tr("觅食方块");
            case EIDOLON_WORKTABLE -> PlayerText.tr("工作台材料与试剂");
            default -> PlayerText.tr("火盆仪式输入（试剂 / 台座 / 焦点）");
        } : isMekanismType() ? switch (type) {
            case MEK_CHEMICAL_INFUSING, MEK_CRYSTALLIZING -> PlayerText.tr("输入（化学品）");
            default -> PlayerText.tr("输入（物品）");
        } : supportsFluids() ? PlayerText.tr("输入（物品最多 9 格 + 流体最多 2 格）") : switch (layout) {
            case CRAFTING_3X3 -> PlayerText.tr("输入（有序配方 3×3）");
            case CREATE_MECHANICAL_9X9 -> PlayerText.tr("输入（动力合成 9×9）");
            case SEQUENCED_ASSEMBLY -> PlayerText.tr("输入与过渡物品");
            case APPLIED_INSCRIBER -> PlayerText.tr("压印器输入（顶部 / 中间 / 底部）");
            case APPLIED_TRANSFORM_FLUID -> PlayerText.tr("物品输入（最多 9 项）+ 流体环境");
            case APPLIED_TRANSFORM_EXPLOSION -> PlayerText.tr("爆炸转化的物品输入（最多 9 项）");
            case LIST9 -> PlayerText.tr("输入（无序）");
            default -> PlayerText.tr("输入");
        };
        graphics.drawString(font, inputLabel,
                left + 16, top + 76, COLOR_TEXT, false);

        if (isGridLayout(layout)) {
            int gridSize = gridSize();
            int slotSize = slotSize();
            int gridX = left + 18;
            int gridY = gridFrameY();
            drawGridFrame(graphics, gridX, gridY, gridSize, slotSize);
            if (layout == InputLayout.BASIN) {
                graphics.drawString(font, PlayerText.tr("流体"), left + 146, top + 109, COLOR_ACCENT, false);
            } else if (layout == InputLayout.APPLIED_TRANSFORM_FLUID) {
                graphics.drawString(font, PlayerText.tr("流体环境"), left + 137, top + 114, COLOR_ACCENT, false);
            }
        } else if (layout == InputLayout.EIDOLON_WORKTABLE) {
            drawCentered(font, graphics, PlayerText.tr("核心配方（3×3）"), left + 18, top + 88, 80, COLOR_SECONDARY);
            drawGridFrame(graphics, left + 18, top + 105, 3, 28, 32);
            drawCentered(font, graphics, PlayerText.tr("试剂（按顺序，最多 4 项）"), left + 136, top + 88, 116, COLOR_SECONDARY);
        } else if (layout == InputLayout.EIDOLON_CRUCIBLE) {
            for (int step = 0; step < 4; step++) {
                graphics.drawString(font, (step + 1) + ".", left + 22, top + 109 + step * 42,
                        COLOR_SECONDARY, false);
            }
        } else if (layout == InputLayout.EIDOLON_RITUAL) {
            drawCentered(font, graphics, PlayerText.tr("试剂"), left + 22, top + 122, 30, COLOR_SECONDARY);
            drawCentered(font, graphics, PlayerText.tr("台座物品（最多 8 项）"), left + 82, top + 109, 124, COLOR_SECONDARY);
            drawCentered(font, graphics, PlayerText.tr("焦点物品（最多 8 项）"), left + 82, top + 194, 124, COLOR_SECONDARY);
        } else if (layout == InputLayout.SMITHING || layout == InputLayout.TWO
                || layout == InputLayout.APPLIED_INSCRIBER) {
            String[] labels = switch (layout) {
                case SMITHING -> new String[]{PlayerText.tr("模板"), PlayerText.tr("基础"), PlayerText.tr("添加物")};
                case APPLIED_INSCRIBER -> new String[]{PlayerText.tr("顶部"), PlayerText.tr("中间"), PlayerText.tr("底部")};
                case TWO -> type == RecipeSnippetGenerator.Type.LYCHEE_ANVIL_CRAFTING
                        ? new String[]{Component.translatable("screen.kubejs_hand_copy.lychee.input.left").getString(),
                                Component.translatable("screen.kubejs_hand_copy.lychee.input.right").getString()}
                        : isPneumaticType() ? pneumaticInputSlotLabels()
                        : isLycheeType() ? new String[]{
                                Component.translatable("screen.kubejs_hand_copy.lychee.input.first").getString(),
                                Component.translatable("screen.kubejs_hand_copy.lychee.input.second").getString()}
                        : new String[]{PlayerText.tr("主输入"), PlayerText.tr("额外输入")};
                default -> new String[]{PlayerText.tr("主输入"), PlayerText.tr("额外输入")};
            };
            for (int index = 0; index < inputCount; index++) {
                int x = inputSlotX(index);
                drawCentered(font, graphics, labels[index], x - (42 - inputSlotSize()) / 2,
                        top + 123, 42, COLOR_SECONDARY);
            }
        } else if (layout == InputLayout.SEQUENCED_ASSEMBLY) {
            drawCentered(font, graphics, PlayerText.tr("初始物品"), inputSlotX(0) - (42 - inputSlotSize()) / 2,
                    top + 123, 42, COLOR_SECONDARY);
            drawCentered(font, graphics, PlayerText.tr("过渡物品"), inputSlotX(1) - (42 - inputSlotSize()) / 2,
                    top + 123, 42, COLOR_SECONDARY);
        }

        for (int index = 0; index < inputCount; index++) {
            int x = inputSlotX(index);
            int y = inputSlotY(index);
            int slotSize = inputSlotSize();
            if (!isGridLayout(layout) || (layout == InputLayout.BASIN && index >= 9)
                    || (layout == InputLayout.APPLIED_TRANSFORM_FLUID && index == 9)) {
                drawSlot(graphics, x, y, slotSize, slotSize, isSlotHighlighted(false, index));
            } else if (isSlotHighlighted(false, index)) {
                LdlibUiStyle.drawSlotHighlight(graphics, x, y, slotSize, slotSize);
            }
            double inputChance = RecipeSnippetGenerator.ieInputChance(type, index) ? outputChances[index] : 1.0;
            drawIngredient(graphics, font, inputs[index], x, y, slotSize, inputChance);
            if (inputs[index] == null && isFluidSlot(false, index)) {
                graphics.drawString(font, PlayerText.tr("液"), x + 3, y + 3, COLOR_ACCENT, false);
            }
        }

        int outputCount = outputSlotCount();
        if (outputCount == 0) {
            if (type == RecipeSnippetGenerator.Type.MEK_CHEMICAL_INFUSING
                    || type == RecipeSnippetGenerator.Type.MEK_DISSOLUTION) {
                drawCentered(font, graphics, PlayerText.tr("输出（化学品）"), left + formWidth() - 114, top + 76, 180, COLOR_TEXT);
            } else if (type == RecipeSnippetGenerator.Type.MEK_ENERGY_CONVERSION) {
                drawCentered(font, graphics, PlayerText.tr("输出（能量）"), left + formWidth() - 114, top + 76, 180, COLOR_TEXT);
            } else if (type == RecipeSnippetGenerator.Type.EIDOLON_RITUAL_BRAZIER_COMMAND) {
                drawCentered(font, graphics, PlayerText.tr("输出（命令列表）"), left + formWidth() - 114, top + 76, 180, COLOR_TEXT);
            } else if (type == RecipeSnippetGenerator.Type.EIDOLON_RITUAL_BRAZIER_LOCATION) {
                drawCentered(font, graphics, PlayerText.tr("输出（结构 ID）"), left + formWidth() - 114, top + 76, 180, COLOR_TEXT);
            } else if (type == RecipeSnippetGenerator.Type.EIDOLON_RITUAL_BRAZIER_SUMMONING) {
                drawCentered(font, graphics, PlayerText.tr("输出（实体 ID）"), left + formWidth() - 114, top + 76, 180, COLOR_TEXT);
            } else if (isIeType()) {
                drawCentered(font, graphics,
                        Component.translatable(type == RecipeSnippetGenerator.Type.IE_MINERAL_MIX
                                ? "screen.kubejs_hand_copy.ie.mineral_output_note"
                                : "screen.kubejs_hand_copy.ie.no_output").getString(),
                        left + formWidth() - 114, top + 76, 180, COLOR_TEXT);
            } else if (isPneumaticType()) {
                drawCentered(font, graphics, Component.translatable("screen.kubejs_hand_copy.pneumatic.no_output").getString(),
                        left + formWidth() - 114, top + 76, 180, COLOR_TEXT);
            }
            return;
        }
        int outputSize = outputSlotSize();
        int outputX = outputSlotX(0);
        int outputY = outputSlotY(0);
        int outputWidth = outputCount > 1 ? outputColumns() * outputSize + (outputColumns() - 1) * 4 : outputSize;
        String outputLabel = DieselRecipeCompatibility.supports(type) ? (DieselRecipeCompatibility.basin(type) ? PlayerText.tr("输出（物品 / 流体）") : DieselRecipeCompatibility.fluidOutputs(type) > 0 ? PlayerText.tr("输出（流体）") : PlayerText.tr("输出（物品）")) : isIeType()
                ? Component.translatable("screen.kubejs_hand_copy.ie.output").getString()
                : isPneumaticType()
                ? pneumaticOutputLabel()
                : isLycheePostType()
                ? Component.translatable("screen.kubejs_hand_copy.lychee.output.drops").getString()
                : type == RecipeSnippetGenerator.Type.MEK_CHEMICAL_INFUSING
                || type == RecipeSnippetGenerator.Type.MEK_DISSOLUTION ? PlayerText.tr("输出（化学品）")
                : type == RecipeSnippetGenerator.Type.MEK_ENERGY_CONVERSION ? PlayerText.tr("输出（能量）")
                : supportsFluids() ? PlayerText.tr("输出（物品 / 流体）")
                : type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY
                ? PlayerText.tr("输出（主产物 / 随机废料）") : outputCount > 1 ? PlayerText.tr("输出（可多项）") : PlayerText.tr("输出");
        drawCenteredStringWithColor(graphics, font, outputLabel,
                outputX + outputWidth / 2, top + 76, COLOR_TEXT);
        if (type == RecipeSnippetGenerator.Type.PNEUMATIC_FLUID_MIXER
                || type == RecipeSnippetGenerator.Type.PNEUMATIC_THERMO_PLANT) {
            String[] labels = type == RecipeSnippetGenerator.Type.PNEUMATIC_FLUID_MIXER
                    ? new String[]{PlayerText.tr("物品"), PlayerText.tr("流体")} : new String[]{PlayerText.tr("流体"), PlayerText.tr("物品")};
            for (int index = 0; index < labels.length; index++) {
                drawCentered(font, graphics, labels[index], outputSlotX(index), top + 123,
                        outputSlotSize(), COLOR_SECONDARY);
            }
        }
        if (hasCreateFluidOutputs()) {
            drawCentered(font, graphics, PlayerText.tr("物品"), outputSlotX(0), top + 101,
                    outputSlotSize() * 2 + 4, COLOR_SECONDARY);
            drawCentered(font, graphics, PlayerText.tr("流体"), outputSlotX(4), top + 101,
                    outputSlotSize(), COLOR_ACCENT);
        }
        for (int index = 0; index < outputCount; index++) {
            int x = outputSlotX(index);
            int y = outputSlotY(index);
            drawSlot(graphics, x, y, outputSize, outputSize, isSlotHighlighted(true, index));
            drawIngredient(graphics, font, outputs[index], x, y, outputSize, outputChances[index]);
            if (outputs[index] == null && isFluidSlot(true, index)) {
                graphics.drawString(font, PlayerText.tr("液"), x + 3, y + 3, COLOR_ACCENT, false);
            }
        }
        int arrowY = outputCount > 1 ? outputGroupCenterY() - 5 : outputY + outputSize / 2 - 5;
        if (!isLycheeType() || inputCount > 0) {
            drawCenteredStringWithColor(graphics, font, "→", inputOutputArrowX(), arrowY, COLOR_TEXT);
        }
        if (outputCount == 1 && outputs[0] == null) {
            drawCentered(font, graphics, "+", outputX, outputY + outputSize / 2 - 4, outputSize, COLOR_SECONDARY);
        }
    }

    private static void drawMIMachineGrid(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (MiAddRecipeCompatibility.supports(type)) { drawMiAddGrid(graphics, font); return; }
        MachineSlotLayout layout = machineSlotLayout();
        for (int side = 0; side < 2; side++) {
            boolean output = side == 1;
            boolean items = output ? RecipeSnippetGenerator.miSupportsItemOutput(type) : RecipeSnippetGenerator.miSupportsItemInput(type);
            boolean fluids = output ? RecipeSnippetGenerator.miSupportsFluidOutput(type) : RecipeSnippetGenerator.miSupportsFluidInput(type);
            int labelY = top + layout.gridY() - 24;
            if (items) drawCentered(font, graphics, output ? PlayerText.tr("物品输出 (9)") : PlayerText.tr("物品输入 (9)"),
                    left + layout.x(output, 0), labelY, layout.itemWidth(), COLOR_TEXT);
            if (fluids) drawCentered(font, graphics, PlayerText.tr("流体 (4)"),
                    left + layout.x(output, 9), labelY, layout.fluidWidth(), COLOR_TEXT);
            for (int index = 0; index < 13; index++) {
                if (!isSupportedMiSlot(output, index)) continue;
                int x = output ? outputSlotX(index) : inputSlotX(index);
                int y = output ? outputSlotY(index) : inputSlotY(index);
                int size = layout.size();
                HoveredIngredient ingredient = output ? outputs[index] : inputs[index];
                drawSlot(graphics, x, y, size, size, isSlotHighlighted(output, index));
                drawIngredient(graphics, font, ingredient, x, y, size, output ? outputChances[index] : miInputChances[index]);
                if (ingredient == null && index >= 9) drawCentered(font, graphics, PlayerText.tr("液"), x, y + size / 2 - 4, size, COLOR_ACCENT);
            }
        }
        drawCentered(font, graphics, "→", left + formWidth() / 2 - 6,
                top + layout.gridY() + layout.itemWidth() / 2 - 4, 12, COLOR_TEXT);
    }

    private static void drawMiAddGrid(GuiGraphics graphics, Font font) {
        String[] labels = {PlayerText.tr("物品输入 (16)"), PlayerText.tr("流体输入 (16)"), PlayerText.tr("物品输出 (16)"), PlayerText.tr("流体输出 (16)")};
        for (int group = 0; group < 4; group++) {
            boolean output = group >= 2;
            int offset = group % 2 * 16;
            int startX = output ? outputSlotX(offset) : inputSlotX(offset);
            drawCentered(font, graphics, labels[group], startX, top + 81, 89, COLOR_TEXT);
            for (int slot = 0; slot < 16; slot++) {
                int index = offset + slot;
                int x = output ? outputSlotX(index) : inputSlotX(index);
                int y = output ? outputSlotY(index) : inputSlotY(index);
                int size = miAddSlotSize();
                drawSlot(graphics, x, y, size, size, isSlotHighlighted(output, index));
                HoveredIngredient value = output ? outputs[index] : inputs[index];
                drawIngredient(graphics, font, value, x, y, size, output ? outputChances[index] : miInputChances[index]);
                if (value == null && index >= 16) graphics.drawString(font, PlayerText.tr("液"), x + 5, y + 5, COLOR_ACCENT, false);
            }
        }
    }

    private static void drawMiAddFields(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        int width = Math.max(120, (formWidth() - 38) / 2);
        int secondX = left + 26 + width;
        drawMiField(graphics, font, PlayerText.tr("输入 FE/t"), 0, ieFields[0], INTEGER_INPUT, left + 16, top + 202, width, mouseX, mouseY);
        graphics.drawString(font, PlayerText.tr("耗时（刻）"), secondX, top + 207, COLOR_TEXT, false);
        drawEditorTextField(graphics, font, "cooking_time", cookingTime, value -> cookingTime = value,
                INTEGER_INPUT, secondX + 92, top + 212, Math.max(45, width - 92), 19, mouseX, mouseY);
        drawMiField(graphics, font, PlayerText.tr("输出 FE/t"), 1, ieFields[1], INTEGER_INPUT, left + 16, top + 239, width, mouseX, mouseY);
        drawMiField(graphics, font, PlayerText.tr("线程上限"), 2, ieFields[2], INTEGER_INPUT, secondX, top + 239, width, mouseX, mouseY);
        graphics.drawString(font, PlayerText.tr("能量 0：无此项条件"), left + 16, top + 281, COLOR_SECONDARY, false);
        drawOldRecipeControls(graphics, font, mouseX, mouseY);
    }

    private static void drawSequenceControls(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        drawButton(graphics, font, inputSlotX(1) - 12, top + 176, 62, 18,
                PlayerText.tr("选择默认"), mouseX, mouseY, false);
        int headerY = top + 198;
        graphics.drawString(font, PlayerText.tr("组装步骤 ") + assemblySteps.size() + "/" + MAX_ASSEMBLY_STEPS,
                left + 16, headerY + 6, COLOR_TEXT, false);
        graphics.drawString(font, PlayerText.tr("循环"), left + 143, headerY + 6, COLOR_SECONDARY, false);
        drawEditorTextField(graphics, font, "assembly_loops", assemblyLoops,
                value -> assemblyLoops = value, INTEGER_INPUT,
                left + 176, headerY, 44, 22, mouseX, mouseY);
        drawButton(graphics, font, sequenceItemRegistrationButtonX(), headerY, 88, 22,
                PlayerText.tr("注册物品"), mouseX, mouseY, false);
        drawButton(graphics, font, left + formWidth() - 78, headerY, 62, 22, PlayerText.tr("+ 步骤"), mouseX, mouseY, false);

        int listX = left + 14;
        int listY = top + 222;
        int listWidth = formWidth() - 28;
        int listHeight = VISIBLE_ASSEMBLY_STEPS * ASSEMBLY_STEP_ROW_HEIGHT + 6;
        drawPanelTexture(graphics, listX, listY, listWidth, listHeight);

        int maxScroll = Math.max(0, assemblySteps.size() - VISIBLE_ASSEMBLY_STEPS);
        assemblyStepScroll = Mth.clamp(assemblyStepScroll, 0, maxScroll);
        int count = Math.min(VISIBLE_ASSEMBLY_STEPS, assemblySteps.size() - assemblyStepScroll);
        if (count <= 0) {
            graphics.drawString(font, PlayerText.tr("添加步骤：压制、部署、注液或切割。"), listX + 10, listY + 12,
                    COLOR_SECONDARY, false);
            return;
        }
        for (int visible = 0; visible < count; visible++) {
            int index = assemblyStepScroll + visible;
            SequencedAssemblyStep step = assemblySteps.get(index);
            int rowY = assemblyStepRowY(visible);
            boolean rowHovered = inside(mouseX, mouseY, listX + 4, rowY, listWidth - 8, 20);
            drawButtonBackground(graphics, listX + 4, rowY, listWidth - 8, 20,
                    rowHovered || pickingAssemblyStep == index);
            drawButton(graphics, font, assemblyStepOperationX(), rowY + 1, 94, 18,
                    (index + 1) + ". " + step.operation().label(), mouseX, mouseY, false);

            if (step.operation().ingredientRequired()) {
                int slotX = assemblyStepIngredientX();
                drawSlot(graphics, slotX, rowY, 22, 20, pickingAssemblyStep == index);
                if (step.ingredient() == null) {
                    graphics.drawString(font, step.operation().fluidRequired() ? PlayerText.tr("液") : PlayerText.tr("物"),
                            slotX + 7, rowY + 6, COLOR_ACCENT, false);
                } else {
                    drawIngredient(graphics, font, step.ingredient(), slotX + 1, rowY + 1, 18, 1.0);
                }
                graphics.drawString(font, step.operation().fluidRequired() ? PlayerText.tr("选择流体") : PlayerText.tr("选择物品"),
                        slotX + 28, rowY + 6, COLOR_SECONDARY, false);
            } else {
                graphics.drawString(font, PlayerText.tr("使用过渡物品加工"), assemblyStepIngredientX(), rowY + 6,
                        COLOR_SECONDARY, false);
            }
            drawButton(graphics, font, assemblyStepDuplicateX(), rowY + 1, 32, 18, PlayerText.tr("复制"), mouseX, mouseY, false);
            drawButton(graphics, font, assemblyStepMoveUpX(), rowY + 1, 18, 18, "↑", mouseX, mouseY, false);
            drawButton(graphics, font, assemblyStepMoveDownX(), rowY + 1, 18, 18, "↓", mouseX, mouseY, false);
            drawButton(graphics, font, assemblyStepRemoveX(), rowY + 1, 22, 18, "×", mouseX, mouseY, false);
            if (inside(mouseX, mouseY, assemblyStepDuplicateX(), rowY + 1, 32, 18)) {
                LdlibUiStyle.drawTooltip(graphics, font, Component.literal(assemblySteps.size() >= MAX_ASSEMBLY_STEPS
                        ? PlayerText.tr("已达到步骤上限") : PlayerText.tr("复制此步骤到下一行")), mouseX, mouseY,
                        left, top, formWidth(), panelHeight);
            } else if (inside(mouseX, mouseY, assemblyStepMoveUpX(), rowY + 1, 18, 18)) {
                LdlibUiStyle.drawTooltip(graphics, font,
                        Component.literal(index == 0 ? PlayerText.tr("已是第一步") : PlayerText.tr("上移步骤")), mouseX, mouseY,
                        left, top, formWidth(), panelHeight);
            } else if (inside(mouseX, mouseY, assemblyStepMoveDownX(), rowY + 1, 18, 18)) {
                LdlibUiStyle.drawTooltip(graphics, font, Component.literal(index == assemblySteps.size() - 1
                        ? PlayerText.tr("已是最后一步") : PlayerText.tr("下移步骤")), mouseX, mouseY,
                        left, top, formWidth(), panelHeight);
            }
        }
        if (assemblySteps.size() > VISIBLE_ASSEMBLY_STEPS) {
            String page = (assemblyStepScroll + 1) + "–" + (assemblyStepScroll + count) + "/" + assemblySteps.size();
            graphics.drawString(font, page, listX + listWidth - font.width(page) - 8,
                    listY + listHeight - 11, COLOR_SECONDARY, false);
        }
    }

    private static int sequenceItemRegistrationButtonX() {
        return left + formWidth() - 174;
    }

    static List<ItemStack> sequenceDefaultItems() {
        List<ItemStack> items = new ArrayList<>();
        for (String value : CREATE_SEQUENCE_DEFAULT_ITEMS) {
            ResourceLocation id = ResourceLocation.tryParse(value);
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                items.add(new ItemStack(BuiltInRegistries.ITEM.get(id)));
            }
        }
        return items;
    }

    static int sequenceDefaultPickerX() { return left + Math.max(14, (panelWidth - 280) / 2); }
    static int sequenceDefaultPickerY() { return top + Math.max(58, (panelHeight - 130) / 2); }

    private static void drawSequenceDefaultPicker(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        int x = sequenceDefaultPickerX(), y = sequenceDefaultPickerY();
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0x88000000);
        drawPanelTexture(graphics, x, y, 280, 130);
        drawCentered(font, graphics, PlayerText.tr("选择机械动力过渡物品"), x, y + 10, 280, COLOR_TEXT);
        List<ItemStack> items = sequenceDefaultItems();
        if (items.isEmpty()) graphics.drawString(font, PlayerText.tr("未找到机械动力默认物品"), x + 14, y + 42, COLOR_SECONDARY, false);
        for (int i = 0; i < items.size(); i++) {
            int rowY = y + 28 + i * 26;
            ItemStack item = items.get(i);
            drawButtonBackground(graphics, x + 10, rowY, 260, 23, inside(mouseX, mouseY, x + 10, rowY, 260, 23));
            graphics.renderItem(item, x + 14, rowY + 3);
            graphics.drawString(font, clipped(font, item.getHoverName().getString(), 220), x + 36, rowY + 7, COLOR_TEXT, false);
        }
        drawCentered(font, graphics, PlayerText.tr("Esc 取消 · 仍可从 JEI 选择其他物品"), x, y + 111, 280, COLOR_SECONDARY);
    }

    private static boolean clickSequenceDefaultPicker(double mouseX, double mouseY, int button) {
        int x = sequenceDefaultPickerX(), y = sequenceDefaultPickerY();
        if (button == 0) {
            List<ItemStack> items = sequenceDefaultItems();
            for (int i = 0; i < items.size(); i++) {
                if (inside(mouseX, mouseY, x + 10, y + 28 + i * 26, 260, 23)) {
                    ItemStack selected = items.get(i);
                    inputs[1] = HoveredIngredient.item(selected);
                    pickingInput = pickingOutput = pickingAssemblyStep = pickingLycheePredicate = -1;
                    clearMultiSlotSelection();
                    choosingSequenceDefaultItem = false;
                    markEditorDraftDirty();
                    status =PlayerText.tr("过渡物品已选择：%s。", selected.getHoverName().getString());
                    return true;
                }
            }
        }
        if (button == 1 || !inside(mouseX, mouseY, x, y, 280, 130)) {
            choosingSequenceDefaultItem = false;
            status =PlayerText.tr("已取消选择过渡物品。");
        }
        return true;
    }

    private static void openSequenceItemRegistration(Font font) {
        registeringSequenceItem = true;
        ensureSequenceItemRegistrationBoxes(font);
        if (sequenceItemIdBox.getValue().isBlank()) sequenceItemIdBox.setValue(defaultSequenceItemId());
        if (sequenceItemNameBox.getValue().isBlank()) sequenceItemNameBox.setValue(defaultSequenceItemName());
        sequenceItemIdBox.setFocused(true);
        sequenceItemNameBox.setFocused(false);
        status =PlayerText.tr("填写物品 ID 后注册；注册物品将在下次重启游戏后出现在 JEI。");
    }

    private static String defaultSequenceItemId() {
        if (outputs[0] != null && !outputs[0].isFluid() && !outputs[0].isTag()) {
            ResourceLocation outputId = BuiltInRegistries.ITEM.getKey(outputs[0].itemStack().getItem());
            if (outputId != null) return "kubejs:incomplete_" + outputId.getPath().replace('/', '_');
        }
        return "kubejs:incomplete_sequenced_component";
    }

    private static String defaultSequenceItemName() {
        if (outputs[0] != null && !outputs[0].isFluid() && !outputs[0].isTag()) {
            return PlayerText.tr("未完成") + outputs[0].itemStack().getHoverName().getString();
        }
        return PlayerText.tr("未完成构件");
    }

    private static void ensureSequenceItemRegistrationBoxes(Font font) {
        if (sequenceItemIdBox == null) {
            sequenceItemIdBox = new EditBox(font, 0, 0, 100, 12, Component.literal(PlayerText.tr("物品 ID")));
            sequenceItemIdBox.setMaxLength(128);
            sequenceItemIdBox.setBordered(false);
            sequenceItemIdBox.setTextColor(LdlibUiStyle.TEXT_FIELD_TEXT);
            sequenceItemIdBox.setTextShadow(false);
            sequenceItemIdBox.setFilter(SINGLE_LINE_INPUT);
            sequenceItemIdBox.setHint(LdlibUiStyle.textFieldHint("kubejs:incomplete_component"));
        }
        if (sequenceItemNameBox == null) {
            sequenceItemNameBox = new EditBox(font, 0, 0, 100, 12, Component.literal(PlayerText.tr("显示名称")));
            sequenceItemNameBox.setMaxLength(128);
            sequenceItemNameBox.setBordered(false);
            sequenceItemNameBox.setTextColor(LdlibUiStyle.TEXT_FIELD_TEXT);
            sequenceItemNameBox.setTextShadow(false);
            sequenceItemNameBox.setFilter(SINGLE_LINE_INPUT);
            sequenceItemNameBox.setHint(LdlibUiStyle.textFieldHint(PlayerText.tr("未完成构件")));
        }
    }

    private static void clearSequenceItemRegistrationFocus() {
        if (sequenceItemIdBox != null) sequenceItemIdBox.setFocused(false);
        if (sequenceItemNameBox != null) sequenceItemNameBox.setFocused(false);
    }

    static int sequenceItemRegistrationX() {
        return left + Math.max(14, (panelWidth - 336) / 2);
    }

    static int sequenceItemRegistrationY() {
        return top + Math.max(58, (panelHeight - 158) / 2);
    }

    private static void drawSequenceItemRegistration(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        int x = sequenceItemRegistrationX();
        int y = sequenceItemRegistrationY();
        int width = 336;
        int height = 158;
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0x88000000);
        drawPanelTexture(graphics, x, y, width, height);
        drawCentered(font, graphics, PlayerText.tr("注册序列组装过渡物品"), x, y + 11, width, COLOR_TEXT);
        drawSeparator(graphics, x + 8, y + 28, width - 16);
        graphics.drawString(font, PlayerText.tr("物品 ID"), x + 14, y + 43, COLOR_TEXT, false);
        graphics.drawString(font, PlayerText.tr("显示名称"), x + 14, y + 72, COLOR_TEXT, false);
        ensureSequenceItemRegistrationBoxes(font);
        LdlibUiStyle.positionTextField(sequenceItemIdBox, x + 75, y + 35, width - 90, 20);
        LdlibUiStyle.positionTextField(sequenceItemNameBox, x + 75, y + 64, width - 90, 20);
        LdlibUiStyle.drawTextFieldBackground(graphics, x + 75, y + 35, width - 90, 20, sequenceItemIdBox.isFocused());
        LdlibUiStyle.drawTextFieldBackground(graphics, x + 75, y + 64, width - 90, 20, sequenceItemNameBox.isFocused());
        sequenceItemIdBox.render(graphics, mouseX, mouseY, 0.0F);
        sequenceItemNameBox.render(graphics, mouseX, mouseY, 0.0F);
        graphics.drawString(font, PlayerText.tr("仅支持 kubejs: 命名空间。注册后需重启游戏，再从 JEI 选择它。"),
                x + 14, y + 96, COLOR_SECONDARY, false);
        drawButton(graphics, font, x + 78, y + 122, 104, 22, PlayerText.tr("注册"), mouseX, mouseY, true);
        drawButton(graphics, font, x + 192, y + 122, 68, 22, PlayerText.tr("取消"), mouseX, mouseY, false);
    }

    private static boolean clickSequenceItemRegistration(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) return true;
        int x = sequenceItemRegistrationX();
        int y = sequenceItemRegistrationY();
        if (button == 1 || !inside(mouseX, mouseY, x, y, 336, 158)) {
            registeringSequenceItem = false;
            clearSequenceItemRegistrationFocus();
            status =PlayerText.tr("已取消注册过渡物品。");
            return true;
        }
        ensureSequenceItemRegistrationBoxes(Minecraft.getInstance().font);
        if (inside(mouseX, mouseY, x + 75, y + 35, 246, 20)) {
            sequenceItemIdBox.mouseClicked(mouseX, mouseY, button);
            sequenceItemIdBox.setFocused(true);
            sequenceItemNameBox.setFocused(false);
            return true;
        }
        if (inside(mouseX, mouseY, x + 75, y + 64, 246, 20)) {
            sequenceItemNameBox.mouseClicked(mouseX, mouseY, button);
            sequenceItemNameBox.setFocused(true);
            sequenceItemIdBox.setFocused(false);
            return true;
        }
        if (inside(mouseX, mouseY, x + 78, y + 122, 104, 22)) {
            try {
                KubeJsItemRegistrar.Registration registration = KubeJsItemRegistrar.register(
                        Minecraft.getInstance().gameDirectory.toPath(), sequenceItemIdBox.getValue(),
                        sequenceItemNameBox.getValue());
                Minecraft.getInstance().keyboardHandler.setClipboard(registration.id());
                registeringSequenceItem = false;
                clearSequenceItemRegistrationFocus();
                status =registration.alreadyPresent() ? PlayerText.tr("注册脚本已有 %s；ID 已复制。重启后可从 JEI 选择。", registration.id()) : PlayerText.tr("已注册 %s；ID 已复制。请重启游戏后从 JEI 选择。", registration.id());
                stageMessage =PlayerText.tr("启动脚本已写入 %s", registration.file().getFileName());
            } catch (IOException | IllegalArgumentException exception) {
                status =PlayerText.tr("注册物品失败：%s", (exception.getMessage() == null
                        ? exception.getClass().getSimpleName() : exception.getMessage()));
            }
            return true;
        }
        if (inside(mouseX, mouseY, x + 192, y + 122, 68, 22)) {
            registeringSequenceItem = false;
            clearSequenceItemRegistrationFocus();
            status =PlayerText.tr("已取消注册过渡物品。");
            return true;
        }
        return true;
    }

    private static int assemblyStepRowY(int visibleIndex) {
        return top + 226 + visibleIndex * ASSEMBLY_STEP_ROW_HEIGHT;
    }

    private static int assemblyStepOperationX() {
        return left + 22;
    }

    private static int assemblyStepIngredientX() {
        return left + 122;
    }

    private static int assemblyStepRemoveX() {
        return left + formWidth() - 42;
    }

    private static int assemblyStepMoveUpX() {
        return assemblyStepRemoveX() - 38;
    }

    private static int assemblyStepDuplicateX() {
        return assemblyStepMoveUpX() - 35;
    }

    private static int assemblyStepMoveDownX() {
        return assemblyStepRemoveX() - 19;
    }

    private static void drawIngredient(GuiGraphics graphics, Font font, HoveredIngredient ingredient,
                                       int x, int y, int size, double chance) {
        if (ingredient == null) return;
        if (ingredient.isFluid()) {
            FluidStack fluid = ingredient.fluidStack();
            ItemStack bucket = new ItemStack(fluid.getFluid().getBucket());
            if (!bucket.isEmpty() && !bucket.is(Items.AIR)) {
                renderStackInSlot(graphics, font, bucket, x, y, size, false);
            } else {
                int blockSize = size >= 28 ? size - 8 : Math.min(16, size - 4);
                int blockInset = (size - blockSize) / 2;
                graphics.fill(x + blockInset, y + blockInset, x + blockInset + blockSize, y + blockInset + blockSize, LdlibUiStyle.FLUID_FILL);
                graphics.drawString(font, PlayerText.tr("液"), x + blockInset + 2, y + blockInset + 2, 0xFFFFFFFF, false);
            }
            String amount = fluid.getAmount() >= 10000 ? (fluid.getAmount() / 1000) + "k" : "" + fluid.getAmount();
            float textScale = Math.min(1.0F, (float) (size - 4) / Math.max(1, font.width(amount)));
            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(x + size - 2 - font.width(amount) * textScale, y + size - 2 - 9 * textScale, 0);
            pose.scale(textScale, textScale, 1.0F);
            graphics.drawString(font, amount, 0, 0, 0xFFFFFFFF, true);
            pose.popPose();
        } else if (!ingredient.itemStack().isEmpty()) {
            renderStackInSlot(graphics, font, ingredient.itemStack(), x, y, size, true);
            if (ingredient.isTag() && size >= 16) {
                graphics.fill(x + 1, y + 1, x + 9, y + 9, LdlibUiStyle.FLUID_FILL);
                graphics.drawString(font, "#", x + 2, y + 1, 0xFFFFFFFF, false);
            }
            if (chance < 0.9999) {
                String percent = Math.round(chance * 100) + "%";
                graphics.drawString(font, percent, x + 2, y + 2, 0xFFFFFF80, true);
            }
        }
    }

    private static void renderStackInSlot(GuiGraphics graphics, Font font, ItemStack stack,
                                          int x, int y, int size, boolean decorations) {
        if (size < 16 || size >= 28) {
            float iconPixels = size >= 28 ? size - 8 : Math.min(12, size - 2);
            PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(x + (size - iconPixels) / 2.0F, y + (size - iconPixels) / 2.0F, 0);
            pose.scale(iconPixels / 16.0F, iconPixels / 16.0F, 1.0F);
            graphics.renderItem(stack, 0, 0);
            if (decorations) graphics.renderItemDecorations(font, stack, 0, 0, "");
            pose.popPose();
            if (decorations && stack.getCount() > 1) {
                String count = Integer.toString(stack.getCount());
                float textScale = Math.min(1.0F, (size - 6.0F) / Math.max(1, font.width(count)));
                pose.pushPose();
                pose.translate(x + size - 3 - font.width(count) * textScale, y + size - 3 - 8 * textScale, 200.0F);
                pose.scale(textScale, textScale, 1);
                graphics.drawString(font, count, 0, 0, 0xFFFFFFFF, true);
                pose.popPose();
            }
        } else {
            int inset = (size - 16) / 2;
            graphics.renderItem(stack, x + inset, y + inset);
            if (decorations) graphics.renderItemDecorations(font, stack, x + inset, y + inset);
        }
    }

    private static String hoveredSlotDescription(int mouseX, int mouseY) {
        if (type == RecipeSnippetGenerator.Type.REMOVE) return null;
        if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY) {
            int first = assemblyStepScroll;
            int last = Math.min(assemblySteps.size(), first + VISIBLE_ASSEMBLY_STEPS);
            for (int index = first; index < last; index++) {
                SequencedAssemblyStep step = assemblySteps.get(index);
                int visible = index - first;
                if (step.operation().ingredientRequired() && step.ingredient() != null
                        && inside(mouseX, mouseY, assemblyStepIngredientX(), assemblyStepRowY(visible), 22, 20)) {
                    return describeIngredient(step.ingredient(), false, index);
                }
            }
        }
        int inputSize = inputSlotSize();
        for (int index = 0; index < inputSlotCount(); index++) {
            if (inputs[index] != null && inside(mouseX, mouseY, inputSlotX(index), inputSlotY(index), inputSize, inputSize)) {
                return describeIngredient(inputs[index], false, index);
            }
        }
        for (int index = 0; index < outputSlotCount(); index++) {
            if (outputs[index] != null && inside(mouseX, mouseY, outputSlotX(index), outputSlotY(index), outputSlotSize(), outputSlotSize())) {
                return describeIngredient(outputs[index], true, index);
            }
        }
        return null;
    }

    private static String describeIngredient(HoveredIngredient ingredient, boolean output, int index) {
        String label = output ? tr("editor.slot.output") : tr("editor.slot.input");
        boolean ltx = LtxRecipeCompatibility.supports(type);
        if (ingredient.isFluid()) {
            FluidStack fluid = ingredient.fluidStack();
            double chanceValue = output ? outputChances[index]
                    : ltx || isMIMachineType() ? miInputChances[index] : 1.0;
            String chance = (ltx ? chanceValue != 1.0
                    : (isMIMachineType() || RecipeSnippetGenerator.ieInputChance(type, index)
                    || RecipeSnippetGenerator.ieOutputChance(type, index)) && chanceValue != 1.0)
                    ? "  " + (ltx && !output ? tr("editor.slot.consume_chance") : tr("editor.slot.chance")) + Math.round(chanceValue * 100) + "%" : "";
            return label + BuiltInRegistries.FLUID.getKey(fluid.getFluid()) + "  " + fluid.getAmount() + " mB" + chance;
        }
        if (ingredient.isTag()) return label + "#" + ingredient.itemTag() + tr("editor.slot.tag");
        ItemStack stack = ingredient.itemStack();
        double chanceValue = output ? outputChances[index]
                : ltx || isMIMachineType() ? miInputChances[index]
                : RecipeSnippetGenerator.ieInputChance(type, index) ? outputChances[index] : 1.0;
        String chance = (ltx ? chanceValue != 1.0
                : (output && (isCreateProcessingType() || isLycheePostType() || isMIMachineType()
                || RecipeSnippetGenerator.ieOutputChance(type, index))
                || !output && (isMIMachineType() || RecipeSnippetGenerator.ieInputChance(type, index)))
                && chanceValue != 1.0)
                ? "  " + (ltx && !output ? tr("editor.slot.consume_chance") : tr("editor.slot.chance")) + Math.round(chanceValue * 100) + "%" : "";
        return label + stack.getHoverName().getString() + " ×" + stack.getCount() + chance;
    }

    public static boolean mouseClicked(Screen screen, double mouseX, double mouseY, int button) {
        if (!isOpen()) {
            return false;
        }
        if (choosingSequenceDefaultItem) {
            return screen == owner && clickSequenceDefaultPicker(mouseX / uiScale, mouseY / uiScale, button);
        }
        if (registeringSequenceItem) {
            if (screen != owner) return false;
            return clickSequenceItemRegistration(mouseX / uiScale, mouseY / uiScale, button);
        }
        if (selectingInputTag) return workshopScreenOverlays.mouseClickedTag(screen, mouseX, mouseY, button);
        if (button == 0 && (selectingOldRecipe || jeiRecipeSelectionAction != JeiRecipeSelectionAction.NONE)
                && (screen == owner || isJeiRecipeScreen(screen))) {
            IRecipeLayoutDrawable<?> layout = oldRecipeLayoutAt(screen, mouseX, mouseY);
            if (layout != null) {
                List<ResourceLocation> recipeIds = recipeSourceIds(layout);
                if (recipeIds.isEmpty()) {
                    oldRecipeSelectionPrompt = "无来源 ID · 试其他配方";
                    return true;
                }
                handleJeiRecipeSelection(screen, recipeIds);
                return true;
            }
            if (screen != owner) return false;
        }
        if (screen != owner) {
            if (isJeiRecipeScreen(screen)) {
                if (selectingOldRecipe || jeiRecipeSelectionAction != JeiRecipeSelectionAction.NONE) return false;
                // Keep the editor open on the JEI recipes GUI and fill the selected slot when possible.
                if (tryFillPickedSlotFromHoveredIngredient()) {
                    closeJeiRecipeScreen(screen);
                    return true;
                }
                return false;
            }
            close();
            return false;
        }
        if (currentRecipePanel.isOpen() && treeFullscreen) {
            workshopScreenOverlays.mouseClickedTree(mouseX, mouseY, button);
            if (!currentRecipePanel.isFullscreen()) {
                treeFullscreen = false;
                layout(owner);
            }
            return true;
        }
        mouseX /= uiScale;
        mouseY /= uiScale;
        if (button != 0 && button != 1) {
            if (currentRecipePanel.isOpen() && inside(mouseX, mouseY, left, top, panelWidth, panelHeight)) {
                currentRecipePanel.mouseClicked(editorMouseX(mouseX), mouseY, button, RecipeCreatorOverlay::stageLoadedRecipe);
            }
            return inside(mouseX, mouseY, left, top, panelWidth, panelHeight);
        }

        if (!inside(mouseX, mouseY, left, top, panelWidth, panelHeight)) {
            scriptInsertPanel.clearFocus();
            currentRecipePanel.clearFocus();
            clearTypeSearchFocus();
            clearRecipeInputFocus();
            if (tryFillPickedSlotFromHoveredIngredient()) return true;
            return false;
        }

        if (button == 0 && inside(mouseX, mouseY, dividerX() - 4, top + 42, 8, panelHeight - 44)) {
            long now = Util.getMillis();
            if (lastStageDividerClickMillis != 0 && now - lastStageDividerClickMillis <= 300) {
                setStageColumnWidth(DEFAULT_STAGE_WIDTH);
                UiScaleConfig.setStageWidth(stageWidth);
                stageDividerDragging = false;
                lastStageDividerClickMillis = 0;
                layout(owner);
                stageMessage = Component.translatable("screen.kubejs_hand_copy.stage.width_reset").getString();
            } else {
                lastStageDividerClickMillis = now;
                stageDividerDragging = true;
                stageDividerDragOffset = (int) Math.round(mouseX - dividerX());
            }
            return true;
        }

        pickingLycheePredicate = -1;

        if (workshopChrome.mouseClickedLocal(mouseX, mouseY, button)) {
            return true;
        }

        if (isStageX(mouseX) && mouseY >= top + 42) {
            // Staging clicks are handled by LDLib2 widgets in WorkshopModularChrome.
            return true;
        }

        mouseX = editorMouseX(mouseX);

        if (currentRecipePanel.isOpen() || scriptInsertPanel.isOpen() || page == Page.TYPE_SELECT
                || uiEditorOpen()) {
            // Tree, insert, type list, and editor clicks are handled by LDLib2 widgets.
            return true;
        }

        return clickEditorForm(mouseX, mouseY, button);
    }

    static boolean clickEditorForm(double mouseX, double mouseY, int button) {
        clearRecipeInputFocus();
        if (type != RecipeSnippetGenerator.Type.REMOVE && type != RecipeSnippetGenerator.Type.EXISTING
                && inside(mouseX, mouseY, left + 122, top + 44, recipeIdFieldWidth(), 26)) {
            if (button == 0) {
                ensureRecipeIdBox(Minecraft.getInstance().font);
                int x = left + 122;
                int y = top + 44;
                int width = recipeIdFieldWidth();
                int height = 26;
                LdlibUiStyle.positionTextField(recipeIdBox, x, y, width, height);
                recipeIdBox.mouseClicked(mouseX, mouseY, button);
                recipeIdBox.setFocused(true);
                idFocused = true;
            }
            return true;
        }
        if (isMIMachineType()) {
            EditBox duration = editorTextFields.get("cooking_time");
            if (duration != null && duration.isMouseOver(mouseX, mouseY)) {
                focusEditorTextField("cooking_time", mouseX, mouseY);
                return true;
            }
        }
        if (hasOldRecipeControls()) {
            int controlsX = oldRecipeControlsX();
            int controlsY = oldRecipeControlsY();
            if (inside(mouseX, mouseY, controlsX, controlsY, oldRecipeCheckboxWidth(), 20)) {
                if (button == 0) {
                    disableOldRecipe = !disableOldRecipe;
                    markEditorDraftDirty();
                    status =disableOldRecipe ? PlayerText.tr("启用旧配方禁用；请选择 JEI 中要移除的具体配方。") : PlayerText.tr("旧配方禁用已关闭；已选 ID 暂时保留。");
                }
                return true;
            }
            int selectX = controlsX + oldRecipeCheckboxWidth() + OLD_RECIPE_CONTROL_GAP;
            int clearX = selectX + OLD_RECIPE_SELECT_WIDTH + OLD_RECIPE_CONTROL_GAP;
            if (inside(mouseX, mouseY, selectX, controlsY, OLD_RECIPE_SELECT_WIDTH, 20)) {
                if (button == 0) openOldRecipeSelector();
                return true;
            }
            if (inside(mouseX, mouseY, clearX, controlsY, OLD_RECIPE_CLEAR_WIDTH, 20)) {
                if (button == 0) {
                    oldRecipeIdsToRemove.clear();
                    oldRecipeTargetItemId = "";
                    markEditorDraftDirty();
                    status =PlayerText.tr("已清空选择的旧配方 ID。");
                }
                return true;
            }
        }
        if (DieselRecipeCompatibility.supports(type) && DieselRecipeCompatibility.heat(type)) {
            EditBox box = editorTextFields.get("cooking_time");
            if (box != null && box.isMouseOver(mouseX, mouseY)) { focusEditorTextField("cooking_time", mouseX, mouseY); return true; }
        }
        if (isCookingType() && inside(mouseX, mouseY, left + 104, top + 245, 76, 26)) {
            focusEditorTextField("cooking_time", mouseX, mouseY);
            return true;
        }
        if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY
                && inside(mouseX, mouseY, left + 176, top + 198, 44, 22)) {
            focusEditorTextField("assembly_loops", mouseX, mouseY);
            return true;
        }
        if (type == RecipeSnippetGenerator.Type.APPLIED_MATTER_CANNON
                && inside(mouseX, mouseY, left + formWidth() - 220, top + 132, 150, 26)) {
            focusEditorTextField("matter_cannon_weight", mouseX, mouseY);
            return true;
        }
        int mekField = mekFieldAt(mouseX, mouseY);
        if (mekField >= 0) {
            focusEditorTextField("mek:" + mekField, mouseX, mouseY);
            return true;
        }
        int lycheeField = lycheeFieldAt(mouseX, mouseY);
        if (lycheeField >= 0) {
            focusEditorTextField("lychee:" + lycheeField, mouseX, mouseY);
            return true;
        }
        if (eidolonKeepNbtButtonAt(mouseX, mouseY)) {
            if (button == 0) {
                eidolonFields[2] = Boolean.toString(!Boolean.parseBoolean(eidolonFields[2]));
                markEditorDraftDirty();
                status =PlayerText.tr("是否保留试剂 NBT：%s", (Boolean.parseBoolean(eidolonFields[2]) ? PlayerText.tr("开启") : PlayerText.tr("关闭")));
            }
            return true;
        }
        int eidolonField = eidolonFieldAt(mouseX, mouseY);
        if (eidolonField >= 0) {
            focusEditorTextField("eidolon:" + eidolonField, mouseX, mouseY);
            return true;
        }
        int ieField = ieFieldAt(mouseX, mouseY);
        if (ieField >= 0) {
            focusEditorTextField("ie:" + ieField, mouseX, mouseY);
            return true;
        }
        int pneumaticKindField = pneumaticTradeKindButtonAt(mouseX, mouseY);
        if (pneumaticKindField >= 0) {
            ieFields[pneumaticKindField] = Boolean.toString(!Boolean.parseBoolean(ieFields[pneumaticKindField]));
            markEditorDraftDirty();
            if (pneumaticKindField == 22 && inputs[0] != null && inputs[0].isFluid() != Boolean.parseBoolean(ieFields[22])) {
                inputs[0] = null;
            }
            if (pneumaticKindField == 23 && outputs[0] != null && outputs[0].isFluid() != Boolean.parseBoolean(ieFields[23])) {
                outputs[0] = null;
            }
            status =type == RecipeSnippetGenerator.Type.PNEUMATIC_AMADRON ? PlayerText.tr("阿玛德隆交易槽类型已切换；需要时请重新从 JEI 选择。") : PlayerText.tr("热框冷却输入类型已切换；需要时请重新从 JEI 选择。");
            return true;
        }
        int lycheePredicate = lycheePredicateButtonAt(mouseX, mouseY);
        if (lycheePredicate >= 0) {
            if (button == 1) {
                lycheeFields[lycheePredicate] = "";
                markEditorDraftDirty();
                status = Component.translatable(
                        "screen.kubejs_hand_copy.lychee.status.predicate_cleared").getString();
            } else {
                pickingInput = -1;
                pickingOutput = -1;
                pickingAssemblyStep = -1;
                pickingLycheePredicate = lycheePredicate;
                status = Component.translatable(
                        "screen.kubejs_hand_copy.lychee.status.pick_block").getString();
            }
            return true;
        }
        if ((supportsFluids() || DieselRecipeCompatibility.supports(type) && DieselRecipeCompatibility.heat(type)) && inside(mouseX, mouseY, left + formWidth() - 150, top + 235, 132, 23)) {
            heatLevel = (heatLevel + 1) % 3;
            markEditorDraftDirty();
            status =PlayerText.tr("加热条件：%s", heatConditionLabel());
            return true;
        }

        if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY
                && clickSequenceControls(mouseX, mouseY, button)) return true;

        if (type != RecipeSnippetGenerator.Type.REMOVE) {
            InputLayout layout = inputLayout();
            int slotSize = inputSlotSize();
            for (int index = 0; index < inputSlotCount(); index++) {
                if (!isSupportedMiSlot(false, index)) continue;
                int x = inputSlotX(index);
                int y = inputSlotY(index);
                if (inside(mouseX, mouseY, x, y, slotSize, slotSize)) {
                    if (type == RecipeSnippetGenerator.Type.IE_MINERAL_MIX && !Screen.hasShiftDown()) {
                        chooseOldRecipeTargetSlot(index);
                    }
                    if (button == 1) {
                        inputs[index] = null;
                        multiSelectedInputs.remove(index);
                        if (isMIMachineType() || LtxRecipeCompatibility.supports(type)) miInputChances[index] = 1.0;
                        if (RecipeSnippetGenerator.ieInputChance(type, index)) outputChances[index] = 1.0;
                        markEditorDraftDirty();
                        status =PlayerText.tr("输入槽已清空。");
                    } else if (Screen.hasShiftDown()) {
                        toggleMultiSlotSelection(false, index);
                    } else {
                        clearMultiSlotSelection();
                        pickingInput = index;
                        pickingOutput = -1;
                        status =isFluidSlot(false, index) ? PlayerText.tr("现在点击 JEI 中的输入流体。") : PlayerText.tr("现在点击 JEI 中的输入物品。");
                    }
                    return true;
                }
            }

            for (int index = 0; index < outputSlotCount(); index++) {
                if (!isSupportedMiSlot(true, index)) continue;
                if (inside(mouseX, mouseY, outputSlotX(index), outputSlotY(index), outputSlotSize(), outputSlotSize())) {
                    if (!Screen.hasShiftDown()) chooseOldRecipeTargetSlot(index);
                    if (button == 1) {
                        outputs[index] = null;
                        multiSelectedOutputs.remove(index);
                        outputChances[index] = 1.0;
                        markEditorDraftDirty();
                        status =PlayerText.tr("输出槽已清空。");
                    } else if (Screen.hasShiftDown()) {
                        toggleMultiSlotSelection(true, index);
                    } else {
                        clearMultiSlotSelection();
                        pickingOutput = index;
                        pickingInput = -1;
                        status =isFluidSlot(true, index) ? PlayerText.tr("现在点击 JEI 中的输出流体。") : PlayerText.tr("现在点击 JEI 中的输出物品。");
                    }
                    return true;
                }
            }
        }

        if (inside(mouseX, mouseY, left + formWidth() - 224, top + panelHeight - 35, 126, 23)) {
            if (type == RecipeSnippetGenerator.Type.REMOVE) {
                JeiRecipeSelectionAction requested = JeiRecipeSelectionAction.REMOVE;
                if (jeiRecipeSelectionAction == requested) {
                    jeiRecipeSelectionAction = JeiRecipeSelectionAction.NONE;
                    jeiSelectionScreenSeen = false;
                    oldRecipeSelectionPrompt = "";
                    status =PlayerText.tr("已取消 JEI 配方选择。");
                } else {
                    startJeiRecipeSelection(requested);
                }
                return true;
            }
            if (type == RecipeSnippetGenerator.Type.EXISTING) {
                status =PlayerText.tr("请在脚本插入页的“管理代码块”中编辑已写入的配方。");
                return true;
            }
            stageRecipe();
            return true;
        }
        if (inside(mouseX, mouseY, left + formWidth() - 88, top + panelHeight - 35, 72, 23)) {
            close();
            return true;
        }
        return true;
    }

    private static boolean clickSequenceControls(double mouseX, double mouseY, int button) {
        int addX = left + formWidth() - 78;
        if (inside(mouseX, mouseY, inputSlotX(1) - 12, top + 176, 62, 18)) {
            if (button == 0) {
                clearRecipeInputFocus();
                choosingSequenceDefaultItem = true;
            }
            return true;
        }
        if (inside(mouseX, mouseY, sequenceItemRegistrationButtonX(), top + 198, 88, 22)) {
            if (button == 0) openSequenceItemRegistration(Minecraft.getInstance().font);
            return true;
        }
        if (inside(mouseX, mouseY, addX, top + 198, 62, 22)) {
            if (button == 0) {
                if (assemblySteps.size() >= MAX_ASSEMBLY_STEPS) {
                    status =PlayerText.tr("组装步骤最多添加 %s 步。", MAX_ASSEMBLY_STEPS);
                } else {
                    assemblySteps.add(new SequencedAssemblyStep());
                    assemblyStepScroll = Math.max(0, assemblySteps.size() - VISIBLE_ASSEMBLY_STEPS);
                    markEditorDraftDirty();
                    status =PlayerText.tr("已添加组装步骤；点击步骤类型切换操作。");
                }
            }
            return true;
        }

        int listX = left + 14;
        int listY = top + 222;
        int listWidth = formWidth() - 28;
        int listHeight = VISIBLE_ASSEMBLY_STEPS * ASSEMBLY_STEP_ROW_HEIGHT + 6;
        if (!inside(mouseX, mouseY, listX, listY, listWidth, listHeight)) return false;

        int visible = (int) ((mouseY - (top + 226)) / ASSEMBLY_STEP_ROW_HEIGHT);
        int index = assemblyStepScroll + visible;
        if (visible < 0 || visible >= VISIBLE_ASSEMBLY_STEPS || index < 0 || index >= assemblySteps.size()) {
            return true;
        }

        SequencedAssemblyStep step = assemblySteps.get(index);
        int rowY = assemblyStepRowY(visible);
        if (inside(mouseX, mouseY, assemblyStepOperationX(), rowY + 1, 94, 18)) {
            if (button == 0 || button == 1) {
                step.operation(step.operation().next(button == 1 ? -1 : 1));
                markEditorDraftDirty();
                status =PlayerText.tr("步骤类型已切换为“%s”；原步骤输入已清除。", step.operation().label());
            }
            return true;
        }
        if (inside(mouseX, mouseY, assemblyStepMoveUpX(), rowY + 1, 18, 18)) {
            if (button == 0) moveAssemblyStep(index, -1);
            return true;
        }
        if (inside(mouseX, mouseY, assemblyStepDuplicateX(), rowY + 1, 32, 18)) {
            if (button == 0) duplicateAssemblyStep(index);
            return true;
        }
        if (inside(mouseX, mouseY, assemblyStepMoveDownX(), rowY + 1, 18, 18)) {
            if (button == 0) moveAssemblyStep(index, 1);
            return true;
        }
        if (inside(mouseX, mouseY, assemblyStepRemoveX(), rowY + 1, 22, 18)) {
            if (button == 0) {
                assemblySteps.remove(index);
                if (pickingAssemblyStep == index) pickingAssemblyStep = -1;
                else if (pickingAssemblyStep > index) pickingAssemblyStep--;
                assemblyStepScroll = Mth.clamp(assemblyStepScroll, 0,
                        Math.max(0, assemblySteps.size() - VISIBLE_ASSEMBLY_STEPS));
                markEditorDraftDirty();
                status =PlayerText.tr("已删除组装步骤。");
            }
            return true;
        }
        if (step.operation().ingredientRequired()
                && inside(mouseX, mouseY, assemblyStepIngredientX(), rowY, 22, 20)) {
            if (button == 1) {
                step.ingredient(null);
                if (pickingAssemblyStep == index) pickingAssemblyStep = -1;
                markEditorDraftDirty();
                status =PlayerText.tr("步骤输入已清空。");
            } else if (button == 0) {
                pickingAssemblyStep = index;
                pickingInput = -1;
                pickingOutput = -1;
                status =step.operation().fluidRequired() ? PlayerText.tr("现在点击 JEI 中的输入流体。") : PlayerText.tr("现在点击 JEI 中的输入物品。");
            }
            return true;
        }
        return true;
    }

    private static void moveAssemblyStep(int index, int direction) {
        int target = index + direction;
        if (target < 0 || target >= assemblySteps.size()) {
            status =target < 0 ? PlayerText.tr("此步骤已经在最前面。") : PlayerText.tr("此步骤已经在最后面。");
            return;
        }
        SequencedAssemblyStep moved = assemblySteps.remove(index);
        assemblySteps.add(target, moved);
        if (pickingAssemblyStep == index) pickingAssemblyStep = target;
        else if (pickingAssemblyStep == target) pickingAssemblyStep = index;
        markEditorDraftDirty();
        status =PlayerText.tr("组装步骤已%s。", (direction < 0 ? PlayerText.tr("上移") : PlayerText.tr("下移")));
    }

    private static void duplicateAssemblyStep(int index) {
        if (assemblySteps.size() >= MAX_ASSEMBLY_STEPS) {
            status =PlayerText.tr("组装步骤最多添加 %s 步。", MAX_ASSEMBLY_STEPS);
            return;
        }
        SequencedAssemblyStep source = assemblySteps.get(index);
        SequencedAssemblyStep duplicate = new SequencedAssemblyStep();
        duplicate.operation(source.operation());
        if (source.ingredient() != null) {
            HoveredIngredient ingredient = source.ingredient();
            duplicate.ingredient(ingredient.isFluid()
                    ? HoveredIngredient.fluid(ingredient.fluidStack())
                    : HoveredIngredient.item(ingredient.itemStack()));
        }
        int insertIndex = index + 1;
        assemblySteps.add(insertIndex, duplicate);
        if (pickingAssemblyStep > index) pickingAssemblyStep++;
        if (insertIndex >= assemblyStepScroll + VISIBLE_ASSEMBLY_STEPS) {
            assemblyStepScroll = insertIndex - VISIBLE_ASSEMBLY_STEPS + 1;
        }
        markEditorDraftDirty();
        status =PlayerText.tr("已复制步骤及其输入，并插入到下一行。");
    }

    private static boolean clickTypeGroupHeader(double mouseX, double mouseY) {
        int listTop = top + TYPE_LIST_TOP;
        int listBottom = top + panelHeight - TYPE_LIST_BOTTOM_MARGIN;
        int listX = left + 14;
        int listWidth = formWidth() - 28;
        for (TypeGroupLayout group : typeGroupLayouts()) {
            int y = listTop + group.headerOffset() - typeScroll;
            if (!inside(mouseX, mouseY, listX, y, listWidth - 12, TYPE_GROUP_HEADER_HEIGHT)
                    || y < listTop || y + TYPE_GROUP_HEADER_HEIGHT > listBottom) continue;
            if (!collapsedTypeGroups.remove(group.key())) collapsedTypeGroups.add(group.key());
            RecipeTypeViewConfig.saveCollapsedGroups(Minecraft.getInstance().gameDirectory.toPath(),
                    collapsedTypeGroups);
            typeCursorIndex = 0;
            typeKeyboardNavigation = false;
            typeScroll = Mth.clamp(typeScroll, 0, maxTypeScroll());
            status =collapsedTypeGroups.contains(group.key()) ? PlayerText.tr("已收起“%s”配方分类。", typeGroupTitle(group.key())) : PlayerText.tr("已展开“%s”配方分类。", typeGroupTitle(group.key()));
            return true;
        }
        return false;
    }

    private static void clickTypeCard(double mouseX, double mouseY) {
        int listTop = top + TYPE_LIST_TOP;
        int listBottom = top + panelHeight - TYPE_LIST_BOTTOM_MARGIN;
        int listX = left + 14;
        int cardWidth = typeCardWidth();
        for (TypeGroupLayout group : typeGroupLayouts()) {
            for (TypeCardRow row : group.rows()) {
                int y = listTop + row.topOffset() - typeScroll;
                if (y < listTop || y + TYPE_CARD_HEIGHT > listBottom) continue;
                if (inside(mouseX, mouseY, listX, y, cardWidth, TYPE_CARD_HEIGHT)) {
                    moveTypeCursorTo(row.first());
                    typeKeyboardNavigation = false;
                    int starX = listX + cardWidth - 23;
                    if (inside(mouseX, mouseY, starX, y + 4, 18, 20)) {
                        toggleFavoriteRecipeType(row.first());
                        return;
                    }
                    selectRecipeType(row.first());
                    return;
                }
                if (row.second() != null) {
                    int secondX = listX + cardWidth + 8;
                    if (inside(mouseX, mouseY, secondX, y, cardWidth, TYPE_CARD_HEIGHT)) {
                        moveTypeCursorTo(row.second());
                        typeKeyboardNavigation = false;
                        int starX = secondX + cardWidth - 23;
                        if (inside(mouseX, mouseY, starX, y + 4, 18, 20)) {
                            toggleFavoriteRecipeType(row.second());
                            return;
                        }
                        selectRecipeType(row.second());
                        return;
                    }
                }
            }
        }
    }

    private static List<String> filteredStagedRecipes() {
        List<RecipeStageStore.Entry> selected = selectedStagedEntries();
        if (organizeStageOutput) selected = RecipeCodeOrganizer.organize(selected).entries();
        return selected.stream().map(RecipeStageStore.Entry::fragment).toList();
    }

    private static List<RecipeStageStore.Entry> selectedStagedEntries() {
        List<RecipeStageStore.Entry> selected = new ArrayList<>();
        for (int index = 0; index < stagedRecipes.size(); index++) {
            if (stagedCopyFilter == null || stagedRecipeTypes.get(index) == stagedCopyFilter) {
                selected.add(new RecipeStageStore.Entry(stagedRecipes.get(index), stagedRecipeIds.get(index),
                        stagedRecipeTypes.get(index).name(), stagedOriginalRecipeTypes.get(index),
                        stagedGraphDefinitions.get(index), stagedEditorDrafts.get(index)));
            }
        }
        return selected;
    }

    static void onStagedRecipesInsertedIntoScript() {
        stagedRecipes.clear();
        stagedRecipeIds.clear();
        stagedRecipeTypes.clear();
        stagedOriginalRecipeTypes.clear();
        stagedGraphDefinitions.clear();
        stagedEditorDrafts.clear();
        editingStagedIndex = -1;
        lastRemovedStageEntry = null;
        lastRemovedStageIndex = -1;
        stagedCopyFilter = null;
        stageRemoveMode = false;
        clearStageSearchFocus();
        stageSearchQuery = "";
        if (stageSearchBox != null) stageSearchBox.setValue("");
        invalidateStageSearchResults();
        cachedStageLines = null;
        stageScroll = 0;
        stageRemoveScroll = 0;
        stageListCursor = 0;
        if (currentRecipePanel.isOpen()) currentRecipePanel.setStagedRecipes(List.of());
        stageMessage =PlayerText.tr("代码已插入脚本，暂存区已清空");
        saveStagedState();
    }

    private static void restoreStagedState() {
        if (stagedStateLoaded) return;
        stagedStateLoaded = true;
        try {
            RecipeStageStore.Snapshot snapshot = RecipeStageStore.load();
            int unknownTypes = 0;
            for (RecipeStageStore.Entry entry : snapshot.entries()) {
                RecipeSnippetGenerator.Type savedType;
                try {
                    savedType = RecipeSnippetGenerator.Type.valueOf(entry.type());
                } catch (IllegalArgumentException exception) {
                    savedType = RecipeSnippetGenerator.Type.EXISTING;
                    unknownTypes++;
                }
                stagedRecipes.add(entry.fragment());
                stagedRecipeIds.add(entry.recipeId());
                stagedRecipeTypes.add(savedType);
                stagedOriginalRecipeTypes.add(entry.originalRecipeType());
                stagedGraphDefinitions.add(entry.definition());
                stagedEditorDrafts.add(entry.draft());
            }
            invalidateStageSearchResults();
            lastRemovedStageEntry = snapshot.undoEntry();
            lastRemovedStageIndex = lastRemovedStageEntry == null ? -1
                    : Mth.clamp(snapshot.undoIndex(), 0, stagedRecipes.size());
            if (!snapshot.copyFilter().isBlank()) {
                try {
                    stagedCopyFilter = RecipeSnippetGenerator.Type.valueOf(snapshot.copyFilter());
                } catch (IllegalArgumentException ignored) {
                    stagedCopyFilter = null;
                }
            }
            includeEventWrapper = snapshot.includeEventWrapper();
            organizeStageOutput = snapshot.organizeOutput();
            pendingEditorDraft = snapshot.editorDraft();
            pendingEditorDraftEditingIndex = snapshot.editorDraftEditingIndex();
            pendingEditorDraftBaseFragment = snapshot.editorDraftBaseFragment();
            editorDraftDirty = false;
            normalizeStagedCopyFilter();
            cachedStageLines = null;
            stageScroll = 0;
            if (lastRemovedStageEntry != null) {
                stageMessage =PlayerText.tr("已恢复暂存；上次删除可还原");
            } else if (!stagedRecipes.isEmpty()) {
                stageMessage =unknownTypes == 0 ? PlayerText.tr("已从本地恢复 %s 条配方", stagedRecipes.size()) : PlayerText.tr("已恢复配方；%s 个旧类型以通用类型保留", unknownTypes);
            }
        } catch (IOException | RuntimeException exception) {
            stageMessage =PlayerText.tr("本地暂存读取失败；文件仍保留");
            status =PlayerText.tr("暂存恢复失败：%s", (exception.getMessage() == null
                    ? exception.getClass().getSimpleName() : exception.getMessage()));
        }
    }

    private static void saveStagedState() {
        boolean editorDraftSaved = !editorDraftDirty;
        if (editorDraftDirty && hasSelectedRecipeType) {
            RegistryAccess registryAccess = currentRegistryAccess();
            if (registryAccess != null) {
                try {
                    pendingEditorDraft = captureEditorDraft(registryAccess);
                    pendingEditorDraftEditingIndex = editingStagedIndex;
                    pendingEditorDraftBaseFragment = editingStagedIndex >= 0 && editingStagedIndex < stagedRecipes.size()
                            ? stagedRecipes.get(editingStagedIndex) : "";
                    editorDraftSaved = true;
                } catch (RuntimeException exception) {
                    editorDraftSaveAt = Util.getMillis() + 5000L;
                    status =PlayerText.tr("未完成配方草稿无法保存：%s", (exception.getMessage() == null
                            ? exception.getClass().getSimpleName() : exception.getMessage()));
                }
            } else {
                editorDraftSaveAt = Util.getMillis() + 2000L;
            }
        } else if (editorDraftDirty) {
            editorDraftSaved = true;
        }
        List<RecipeStageStore.Entry> entries = new ArrayList<>(stagedRecipes.size());
        for (int index = 0; index < stagedRecipes.size(); index++) {
            entries.add(new RecipeStageStore.Entry(stagedRecipes.get(index), stagedRecipeIds.get(index),
                    stagedRecipeTypes.get(index).name(), stagedOriginalRecipeTypes.get(index),
                    stagedGraphDefinitions.get(index), stagedEditorDrafts.get(index)));
        }
        String filter = stagedCopyFilter == null ? "" : stagedCopyFilter.name();
        try {
            RecipeStageStore.save(new RecipeStageStore.Snapshot(entries, filter, includeEventWrapper,
                    lastRemovedStageEntry, lastRemovedStageIndex, pendingEditorDraft,
                    pendingEditorDraftEditingIndex, pendingEditorDraftBaseFragment, organizeStageOutput));
            if (editorDraftSaved) editorDraftDirty = false;
            String savedMarker = PlayerText.tr("· 自动保存");
            if (!stageMessage.contains(savedMarker)) stageMessage += " " + savedMarker;
        } catch (IOException | RuntimeException exception) {
            stageMessage =PlayerText.tr("暂存已更新，但本地保存失败");
            status =PlayerText.tr("暂存保存失败：%s", (exception.getMessage() == null
                    ? exception.getClass().getSimpleName() : exception.getMessage()));
            if (editorDraftDirty) editorDraftSaveAt = Util.getMillis() + 5000L;
        }
    }

    private static RegistryAccess currentRegistryAccess() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) return minecraft.level.registryAccess();
        if (minecraft.getConnection() != null) return minecraft.getConnection().registryAccess();
        return null;
    }

    private static int findPendingDraftIndex() {
        if (pendingEditorDraft == null || pendingEditorDraftBaseFragment.isBlank()) return -1;
        int exactIndex = pendingEditorDraftEditingIndex;
        if (exactIndex >= 0 && exactIndex < stagedRecipes.size()
                && stagedRecipes.get(exactIndex).equals(pendingEditorDraftBaseFragment)) return exactIndex;
        return stagedRecipes.indexOf(pendingEditorDraftBaseFragment);
    }

    private static void markEditorDraftDirty() {
        if (!isOpen()) return;
        editorDraftDirty = true;
        editorDraftSaveAt = Util.getMillis() + EDITOR_DRAFT_SAVE_DELAY_MS;
    }

    private static void cycleStagedCopyFilter(int direction) {
        List<RecipeSnippetGenerator.Type> available = stagedRecipeTypes.stream().distinct().toList();
        if (available.isEmpty()) {
            stagedCopyFilter = null;
            stageMessage =PlayerText.tr("暂存区为空");
            return;
        }
        int current = stagedCopyFilter == null ? 0 : available.indexOf(stagedCopyFilter) + 1;
        if (current < 0) current = 0;
        int next = Math.floorMod(current + Integer.signum(direction), available.size() + 1);
        stagedCopyFilter = next == 0 ? null : available.get(next - 1);
        cachedStageLines = null;
        stageScroll = 0;
        stageMessage =stagedCopyFilter == null ? PlayerText.tr("显示全部配方类型") : PlayerText.tr("筛选“%s”", stagedCopyFilter.label());
        saveStagedState();
    }

    private static void normalizeStagedCopyFilter() {
        if (stagedCopyFilter != null && !stagedRecipeTypes.contains(stagedCopyFilter)) {
            stagedCopyFilter = null;
        }
    }

    static void selectRecipeType(RecipeSnippetGenerator.Type selected) {
        if (selected == RecipeSnippetGenerator.Type.EXISTING) {
            status = tr("editor.status.existing_elsewhere");
            return;
        }
        clearMultiSlotSelection();
        clearInputTagPicker();
        if (editingStagedIndex >= 0 && selected != type) {
            editingStagedIndex = -1;
            status = tr("editor.status.left_staged_edit");
        }
        if (hasSelectedRecipeType && selected != type) {
            clearRecipeSelections();
            status = tr("editor.status.type_cleared");
        } else {
            status = tr("editor.status.type_kept");
        }
        type = selected;
        typeScrollbarDragging = false;
        if (DieselRecipeCompatibility.supports(type)) { Arrays.fill(ieFields, ""); ieFields[0] = "createdieselgenerators:bar"; cookingTime = "200"; heatLevel = 0; }
        if (isIeType()) resetIeFields();
        if (isMIMachineType()) resetMiFields();
        if (isPneumaticType()) resetPneumaticFields();
        if (AdditionalRecipeCompatibility.supports(type)) AdditionalRecipeCompatibility.reset(type, ieFields, mekFields);
        if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY && inputs[1] == null) {
            applyDefaultSequenceTransitionItem();
        }
        rememberRecentRecipeType(selected);
        hasSelectedRecipeType = true;
        page = Page.EDIT;
        markEditorDraftDirty();
        if (type == RecipeSnippetGenerator.Type.REMOVE) {
            status = tr("editor.status.remove_mode");
        }
    }

    public static boolean mouseDragged(Screen screen, double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!isOpen() || screen != owner) return false;
        if (currentRecipePanel.isOpen() && treeFullscreen) {
            return currentRecipePanel.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        mouseX /= uiScale;
        mouseY /= uiScale;
        if (workshopChrome.mouseDraggedLocal(mouseX, mouseY, button, dragX / uiScale, dragY / uiScale)) {
            return true;
        }
        if (button == 0 && stageDividerDragging) {
            resizeStageDivider(mouseX);
            return true;
        }
        if (page == Page.TYPE_SELECT && typeScrollbarDragging && button == 0) {
            moveTypeScrollbar(mouseY);
            return true;
        }
        if (button == 0 && (stageScrollerDragging || stageListScrollerDragging)) {
            moveStageScrollbar(mouseY);
            return true;
        }
        if (scriptInsertPanel.isOpen() && scriptInsertPanel.mouseDragged(mouseY, button)) return true;
        return currentRecipePanel.isOpen()
                && currentRecipePanel.mouseDragged(editorMouseX(mouseX), mouseY, button, dragX / uiScale, dragY / uiScale);
    }

    public static boolean mouseReleased(Screen screen, double mouseX, double mouseY, int button) {
        if (!isOpen() || screen != owner) return false;
        if (currentRecipePanel.isOpen() && treeFullscreen) {
            return currentRecipePanel.mouseReleased(mouseX, mouseY, button);
        }
        workshopChrome.mouseReleasedLocal(mouseX / uiScale, mouseY / uiScale, button);
        boolean releasedStageDivider = button == 0 && stageDividerDragging;
        if (releasedStageDivider) {
            stageDividerDragging = false;
            UiScaleConfig.setStageWidth(stageWidth);
            stageMessage = Component.translatable("screen.kubejs_hand_copy.stage.width_saved", stageWidth).getString();
        }
        boolean releasedTypeScrollbar = button == 0 && typeScrollbarDragging;
        if (button == 0) typeScrollbarDragging = false;
        boolean releasedStageScrollbar = button == 0 && (stageScrollerDragging || stageListScrollerDragging);
        if (button == 0) {
            stageScrollerDragging = false;
            stageListScrollerDragging = false;
        }
        boolean releasedScriptScroller = scriptInsertPanel.isOpen() && scriptInsertPanel.mouseReleased(button);
        return releasedStageDivider || releasedTypeScrollbar || releasedStageScrollbar || releasedScriptScroller || currentRecipePanel.isOpen()
                && currentRecipePanel.mouseReleased(editorMouseX(mouseX / uiScale), mouseY / uiScale, button);
    }

    private static void resizeStageDivider(double mouseX) {
        int dividerOffset = (int) Math.round(mouseX - stageDividerDragOffset - left);
        int targetWidth = STAGE_ON_LEFT ? dividerOffset : panelWidth - dividerOffset;
        int resized = Mth.clamp(targetWidth, UiScaleConfig.MIN_STAGE_WIDTH, UiScaleConfig.MAX_STAGE_WIDTH);
        if (resized == stageWidth) return;
        setStageColumnWidth(resized);
        layout(owner);
    }

    public static boolean mouseScrolled(Screen screen, double mouseX, double mouseY, double deltaY) {
        if (isOpen() && screen == owner && (choosingSequenceDefaultItem || registeringSequenceItem)) return true;
        if (!isOpen() || screen != owner || deltaY == 0) {
            return false;
        }
        if (currentRecipePanel.isOpen() && treeFullscreen) {
            return workshopScreenOverlays.mouseScrolledTree(mouseX, mouseY, deltaY);
        }
        mouseX /= uiScale;
        mouseY /= uiScale;
        if (workshopChrome.mouseScrolledLocal(mouseX, mouseY, deltaY)) {
            return true;
        }
        if (!inside(mouseX, mouseY, left, top, panelWidth, panelHeight)) return false;
        if (inside(mouseX, mouseY, stageLeft() + 10, top + 92, stageWidth() - 20, 22)) {
            cycleStagedCopyFilter(deltaY > 0 ? 1 : -1);
            return true;
        }
        if (isStageX(mouseX)) {
            if (stageRemoveMode) {
                int visibleRows = stageListVisibleRows();
                int maxScroll = Math.max(0, filteredStageIndices().size() - visibleRows);
                stageRemoveScroll = Mth.clamp(stageRemoveScroll + (deltaY < 0 ? 3 : -3), 0, maxScroll);
                keepStageListCursorVisible(filteredStageIndices().size(), visibleRows);
                return true;
            }
            int maxScroll = Math.max(0, stagePreviewLines(Minecraft.getInstance().font).size() - stageVisibleLines());
            stageScroll = Mth.clamp(stageScroll + (deltaY < 0 ? 3 : -3), 0, maxScroll);
            return true;
        }
        mouseX = editorMouseX(mouseX);
        if (currentRecipePanel.isOpen()) {
            currentRecipePanel.mouseScrolled(mouseX, mouseY, deltaY);
            return true;
        }
        if (scriptInsertPanel.isOpen()) {
            scriptInsertPanel.mouseScrolled(mouseX, mouseY, deltaY);
            return true;
        }
        if (page == Page.EDIT && type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY
                && inside(mouseX, mouseY, left + 14, top + 222, formWidth() - 28,
                VISIBLE_ASSEMBLY_STEPS * ASSEMBLY_STEP_ROW_HEIGHT + 6)) {
            int visible = (int) ((mouseY - (top + 226)) / ASSEMBLY_STEP_ROW_HEIGHT);
            int index = assemblyStepScroll + visible;
            if (visible >= 0 && visible < VISIBLE_ASSEMBLY_STEPS && index >= 0 && index < assemblySteps.size()) {
                SequencedAssemblyStep step = assemblySteps.get(index);
                if (step.operation().ingredientRequired() && step.ingredient() != null
                        && inside(mouseX, mouseY, assemblyStepIngredientX(), assemblyStepRowY(visible), 22, 20)
                        && step.ingredient().isFluid()) {
                    return adjustIngredient(step.ingredient(), false, index, deltaY);
                }
            }
            int maxStepScroll = Math.max(0, assemblySteps.size() - VISIBLE_ASSEMBLY_STEPS);
            assemblyStepScroll = Mth.clamp(assemblyStepScroll + (deltaY < 0 ? 1 : -1), 0, maxStepScroll);
            return true;
        }
        if (page == Page.EDIT && type != RecipeSnippetGenerator.Type.REMOVE) {
            int inputSize = inputSlotSize();
            for (int index = 0; index < inputSlotCount(); index++) {
                if (!isSupportedMiSlot(false, index)) continue;
                if (inside(mouseX, mouseY, inputSlotX(index), inputSlotY(index), inputSize, inputSize)
                        && adjustIngredient(inputs[index], false, index, deltaY)) return true;
            }
            for (int index = 0; index < outputSlotCount(); index++) {
                if (!isSupportedMiSlot(true, index)) continue;
                if (inside(mouseX, mouseY, outputSlotX(index), outputSlotY(index), outputSlotSize(), outputSlotSize())
                        && adjustIngredient(outputs[index], true, index, deltaY)) return true;
            }
            return false;
        }
        if (page != Page.TYPE_SELECT) return false;
        typeScroll = Mth.clamp(typeScroll + (deltaY < 0 ? 36 : -36), 0, maxTypeScroll());
        return true;
    }

    private static boolean adjustIngredient(HoveredIngredient ingredient, boolean output, int index, double deltaY) {
        if (ingredient == null) return false;
        int direction = deltaY > 0 ? 1 : -1;
        return adjustIngredientValue(ingredient, output, index, direction);
    }

    private static boolean adjustIngredientValue(HoveredIngredient ingredient, boolean output, int index, int direction) {
        if (BotaniaRecipeCompatibility.stateType(type)) {
            status = tr("editor.hint.botania_state");
            return true;
        }
        if (LtxRecipeCompatibility.supports(type) && Screen.hasShiftDown()) {
            // LTX exposes per-entry consume_chance on inputs and chance on results; both use this array.
            double[] chances = output ? outputChances : miInputChances;
            double previous = chances[index];
            chances[index] = Mth.clamp(Math.round(chances[index] * 20 + direction) / 20.0, 0.0, 1.0);
            if (chances[index] != previous) markEditorDraftDirty();
            status = (output ? PlayerText.tr("产出概率：") : PlayerText.tr("输入消耗概率：")) + Math.round(chances[index] * 100) + "%"
                    + (chances[index] == 0 ? PlayerText.tr("（不消耗）") : "。");
            return true;
        }
        if (isMIMachineType() && Screen.hasShiftDown()) {
            double[] chances = output ? outputChances : miInputChances;
            double minimum = output ? 0.05 : 0.0;
            double previous = chances[index];
            chances[index] = Mth.clamp(Math.round(chances[index] * 20 + direction) / 20.0, minimum, 1.0);
            if (chances[index] != previous) markEditorDraftDirty();
            status = (output ? PlayerText.tr("产出概率：") : PlayerText.tr("消耗概率：")) + Math.round(chances[index] * 100) + "%。";
            return true;
        }
        if (ingredient.isFluid()) {
            if (!output && type == RecipeSnippetGenerator.Type.APPLIED_TRANSFORM_FLUID) {
                status =PlayerText.tr("环境按流体标签匹配；生成代码会添加 # 前缀，数量不参与匹配。");
                return true;
            }
            FluidStack fluid = ingredient.fluidStack();
            int previous = fluid.getAmount();
            int step = LtxRecipeCompatibility.supports(type)
                    ? Screen.hasControlDown() ? 1000 : 1
                    : isMIMachineType()
                    ? Screen.hasControlDown() ? 1000 : 100
                    : Screen.hasControlDown() ? (Screen.hasShiftDown() ? 10 : 1000)
                    : Screen.hasShiftDown() ? 100 : 1;
            fluid.setAmount((int) Mth.clamp((long) fluid.getAmount() + (long) direction * step, 1L, 2000000000L));
            if (fluid.getAmount() != previous) markEditorDraftDirty();
            status = BuiltInRegistries.FLUID.getKey(fluid.getFluid()) + "：" + fluid.getAmount() + " mB。";
            return true;
        }
        if (!output && RecipeSnippetGenerator.ieInputChance(type, index) && Screen.hasShiftDown()) {
            double previous = outputChances[index];
            outputChances[index] = Mth.clamp(Math.round(outputChances[index] * 20 + direction) / 20.0, 0.05, 1.0);
            if (outputChances[index] != previous) markEditorDraftDirty();
            status =PlayerText.tr("矿物出现权重：「%s%」。", Math.round(outputChances[index] * 100));
            return true;
        }
        if (output && (isCreateProcessingType() || isLycheePostType() || isMIMachineType()
                || RecipeSnippetGenerator.ieOutputChance(type, index)) && Screen.hasShiftDown()) {
            double previous = outputChances[index];
            outputChances[index] = Mth.clamp(Math.round(outputChances[index] * 20 + direction) / 20.0, 0.05, 1.0);
            if (outputChances[index] != previous) markEditorDraftDirty();
            status =PlayerText.tr("输出概率：%s% 。", Math.round(outputChances[index] * 100));
            return true;
        }
        if (output || type.name().startsWith("MEK_") || isLycheePostType() || supportsSizedItemInput()) {
            ItemStack stack = ingredient.itemStack();
            int previous = stack.getCount();
            stack.setCount(Mth.clamp(stack.getCount() + direction, 1, stack.getMaxStackSize()));
            if (stack.getCount() != previous) markEditorDraftDirty();
            status =PlayerText.tr("%s数量：%s。", (output ? PlayerText.tr("输出") : PlayerText.tr("输入")), stack.getCount());
            return true;
        }
        return false;
    }

    public static boolean jeiBookmarkKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (!isOpen() || event.getScreen() != owner || selectingInputTag
                || choosingSequenceDefaultItem || registeringSequenceItem) return false;
        var jei = JeiCopyPlugin.runtime();
        if (jei == null || idFocused || focusedEditorTextField() != null
                || timeFocused || loopsFocused || matterCannonWeightFocused
                || mekFieldFocused >= 0 || lycheeFieldFocused >= 0 || eidolonFieldFocused >= 0
                || ieFieldFocused >= 0 || stageSearchFocused || typeSearchFocused
                || currentRecipePanel.hasTextFocus() || scriptInsertPanel.hasTextFocus() || ldlibTextFocused()
                || jei.getIngredientListOverlay().hasKeyboardFocus()) return false;
        try {
            if (!jei.getKeyMappings().getBookmark().isActiveAndMatches(
                    InputConstants.getKey(event.getKeyCode(), event.getScanCode()))) return false;
            var hovered = jei.getBookmarkOverlay().getIngredientUnderMouse();
            if (hovered.isEmpty()) hovered = jei.getIngredientListOverlay().getIngredientUnderMouse();
            if (hovered.isEmpty()) return false;
            var ingredient = hovered.get();
            var bookmarks = jei.getBookmarkManager();
            boolean removing = bookmarks.contains(ingredient);
            boolean changed = removing ? bookmarks.remove(ingredient) : bookmarks.add(ingredient);
            if (changed) stageMessage =removing ? PlayerText.tr("已取消 JEI 收藏") : PlayerText.tr("已加入 JEI 收藏");
            return true;
        } catch (RuntimeException | LinkageError ignored) {
            // Older JEI versions can use their own input handler.
            return false;
        }
    }

    public static boolean keyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (!isOpen()) {
            return false;
        }
        if (event.getScreen() != owner) {
            if (isJeiRecipeScreen(event.getScreen()) || selectingOldRecipe
                    || jeiRecipeSelectionAction != JeiRecipeSelectionAction.NONE) return false;
            close();
            return false;
        }
        int key = event.getKeyCode();
        if (choosingSequenceDefaultItem) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                choosingSequenceDefaultItem = false;
                status =PlayerText.tr("已取消选择过渡物品。");
            }
            return true;
        }
        if (registeringSequenceItem) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                registeringSequenceItem = false;
                clearSequenceItemRegistrationFocus();
                status =PlayerText.tr("已取消注册过渡物品。");
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                int x = sequenceItemRegistrationX();
                int y = sequenceItemRegistrationY();
                return clickSequenceItemRegistration(x + 79, y + 123, 0);
            }
            if (workshopChrome.keyPressed(key, event.getScanCode(), event.getModifiers())) return true;
            if (sequenceItemIdBox != null && sequenceItemIdBox.isFocused()) {
                sequenceItemIdBox.keyPressed(key, event.getScanCode(), event.getModifiers());
                return true;
            }
            if (sequenceItemNameBox != null && sequenceItemNameBox.isFocused()) {
                sequenceItemNameBox.keyPressed(key, event.getScanCode(), event.getModifiers());
                return true;
            }
            return true;
        }
        if (ldlibTextFocused() && workshopChrome.keyPressed(key, event.getScanCode(), event.getModifiers())) {
            return true;
        }
        if (selectingInputTag && key == GLFW.GLFW_KEY_ESCAPE) {
            clearInputTagPicker();
            status =PlayerText.tr("已取消物品标签选择。");
            return true;
        }
        if (jeiRecipeSelectionAction != JeiRecipeSelectionAction.NONE && key == GLFW.GLFW_KEY_ESCAPE) {
            jeiRecipeSelectionAction = JeiRecipeSelectionAction.NONE;
            jeiSelectionScreenSeen = false;
            oldRecipeSelectionPrompt = "";
            status =PlayerText.tr("已取消 JEI 配方选择。");
            return true;
        }
        var jei = JeiCopyPlugin.runtime();
        if (stageRemoveMode && !stageSearchFocused && Screen.hasControlDown()
                && key == GLFW.GLFW_KEY_F) {
            ensureStageSearch(Minecraft.getInstance().font);
            stageSearchBox.setFocused(true);
            stageSearchFocused = true;
            return true;
        }
        if (stageRemoveMode && stageSearchBox != null && stageSearchBox.isFocused()) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER
                    || key == GLFW.GLFW_KEY_KP_ENTER) {
                clearStageSearchFocus();
                return true;
            }
            stageSearchBox.keyPressed(key, event.getScanCode(), event.getModifiers());
            return true;
        }
        if (stageRemoveMode && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN
                || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER
                || key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_R
                || Screen.hasControlDown() && key == GLFW.GLFW_KEY_C && !Screen.hasShiftDown())) {
            List<Integer> matches = filteredStageIndices();
            if (!matches.isEmpty()) {
                stageListCursor = Mth.clamp(stageListCursor, 0, matches.size() - 1);
                if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
                    int direction = key == GLFW.GLFW_KEY_UP ? -1 : 1;
                    if (Screen.hasAltDown()) moveStagedRecipe(matches.get(stageListCursor), direction);
                    else moveStageListCursor(direction);
                } else if (key == GLFW.GLFW_KEY_DELETE) {
                    removeStagedRecipe(matches.get(stageListCursor));
                } else if (key == GLFW.GLFW_KEY_R) {
                    restoreStagedRecipeToEditor(matches.get(stageListCursor), Screen.hasShiftDown());
                } else {
                    copyStagedRecipe(matches.get(stageListCursor));
                }
            }
            return true;
        }
        if (stageRemoveMode && key == GLFW.GLFW_KEY_ESCAPE) {
            stageRemoveMode = false;
            clearStageSearchFocus();
            stageMessage =PlayerText.tr("已退出单条管理");
            return true;
        }
        if (currentRecipePanel.isOpen()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                if (treeFullscreen) {
                    toggleTreeCanvasFullscreen();
                } else if (!currentRecipePanel.handleEscape()) {
                    currentRecipePanel.close();
                }
                return true;
            }
            if (!currentRecipePanel.hasTextFocus() && jei != null
                    && jei.getIngredientListOverlay().hasKeyboardFocus()) {
                JeiBookmarkPinning.releaseForJeiInteraction();
                return false;
            }
            currentRecipePanel.keyPressed(key, event.getScanCode(), event.getModifiers(), RecipeCreatorOverlay::stageLoadedRecipe);
            return true;
        }
        if (scriptInsertPanel.isOpen()) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                if (!scriptInsertPanel.handleEscape()) scriptInsertPanel.close();
                return true;
            }
            if (!scriptInsertPanel.hasTextFocus() && jei != null
                    && jei.getIngredientListOverlay().hasKeyboardFocus()) {
                JeiBookmarkPinning.releaseForJeiInteraction();
                return false;
            }
            scriptInsertPanel.keyPressed(key, event.getScanCode(), event.getModifiers(),
                    filteredStagedRecipes(), includeEventWrapper);
            return true;
        }
        if (page == Page.TYPE_SELECT && !typeSearchFocused && Screen.hasControlDown()
                && key == GLFW.GLFW_KEY_F) {
            workshopChrome.focusTypeSearch();
            return true;
        }
        if (page == Page.TYPE_SELECT && typeSearchFocused) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER
                    || key == GLFW.GLFW_KEY_KP_ENTER) {
                clearTypeSearchFocus();
                return true;
            }
            return workshopChrome.keyPressed(key, event.getScanCode(), event.getModifiers());
        }
        EditBox focusedEditorBox = focusedEditorTextField();
        if (!idFocused && focusedEditorBox == null && !timeFocused && !loopsFocused && !matterCannonWeightFocused
                && mekFieldFocused < 0 && lycheeFieldFocused < 0 && eidolonFieldFocused < 0 && ieFieldFocused < 0
                && jei != null && jei.getIngredientListOverlay().hasKeyboardFocus()) {
            JeiBookmarkPinning.releaseForJeiInteraction();
            return false;
        }
        if (page == Page.TYPE_SELECT && handleTypeSelectKey(key)) return true;
        if (page == Page.EDIT && Screen.hasControlDown() && Screen.hasShiftDown()
                && key == GLFW.GLFW_KEY_C && focusedEditorBox == null && !idFocused
                && !timeFocused && !loopsFocused && !matterCannonWeightFocused
                && mekFieldFocused < 0 && lycheeFieldFocused < 0 && eidolonFieldFocused < 0
                && ieFieldFocused < 0) {
            copyFilteredStagedRecipes();
            return true;
        }
        if (Screen.hasControlDown() && key == GLFW.GLFW_KEY_Z
                && focusedEditorBox == null
                && !idFocused && !timeFocused && !loopsFocused && !matterCannonWeightFocused
                && mekFieldFocused < 0 && lycheeFieldFocused < 0 && eidolonFieldFocused < 0
                && ieFieldFocused < 0) {
            undoOrRestoreStagedRecipe();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (page == Page.EDIT) {
                clearMultiSlotSelection();
                page = Page.TYPE_SELECT;
                clearRecipeInputFocus();
                pickingInput = -1;
                pickingOutput = -1;
                pickingAssemblyStep = -1;
                pickingLycheePredicate = -1;
            } else {
                close();
            }
            return true;
        }
        if (page == Page.EDIT && recipeIdBox != null && recipeIdBox.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                clearRecipeIdFocus();
                return true;
            }
            recipeIdBox.keyPressed(key, event.getScanCode(), event.getModifiers());
            recipeId = recipeIdBox.getValue();
            return true;
        }
        if (page == Page.EDIT && focusedEditorBox != null) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                clearEditorTextFieldFocus();
                return true;
            }
            focusedEditorBox.keyPressed(key, event.getScanCode(), event.getModifiers());
            return true;
        }
        if (page == Page.EDIT && Screen.hasControlDown()
                && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)
                && !idFocused && !timeFocused && !loopsFocused && !matterCannonWeightFocused
                && mekFieldFocused < 0 && lycheeFieldFocused < 0 && eidolonFieldFocused < 0
                && ieFieldFocused < 0) {
            stageRecipe();
            return true;
        }
        if (page == Page.TYPE_SELECT || (!idFocused && !timeFocused && !loopsFocused
                && !matterCannonWeightFocused && mekFieldFocused < 0 && lycheeFieldFocused < 0
                && eidolonFieldFocused < 0 && ieFieldFocused < 0)) {
            return false;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            clearRecipeInputFocus();
            return true;
        }
        String value = focusedValue();
        if (Screen.hasControlDown() && key == GLFW.GLFW_KEY_A) {
            value = "";
        } else if (Screen.hasControlDown() && key == GLFW.GLFW_KEY_V) {
            value += Minecraft.getInstance().keyboardHandler.getClipboard();
        } else if (key == GLFW.GLFW_KEY_BACKSPACE && !value.isEmpty()) {
            value = value.substring(0, value.offsetByCodePoints(value.length(), -1));
        } else if (key == GLFW.GLFW_KEY_DELETE) {
            value = "";
        }
        setFocusedValue(value);
        return true;
    }

    public static boolean charTyped(ScreenEvent.CharacterTyped.Pre event) {
        if (isOpen() && event.getScreen() == owner && choosingSequenceDefaultItem) return true;
        if (isOpen() && event.getScreen() == owner && registeringSequenceItem) {
            if (workshopChrome.charTyped(event.getCodePoint(), event.getModifiers())) return true;
            if (sequenceItemIdBox != null && sequenceItemIdBox.isFocused()) {
                sequenceItemIdBox.charTyped(event.getCodePoint(), event.getModifiers());
            } else if (sequenceItemNameBox != null && sequenceItemNameBox.isFocused()) {
                sequenceItemNameBox.charTyped(event.getCodePoint(), event.getModifiers());
            }
            return true;
        }
        if (isOpen() && event.getScreen() == owner && ldlibTextFocused()) {
            return workshopChrome.charTyped(event.getCodePoint(), event.getModifiers());
        }
        if (isOpen() && event.getScreen() == owner && currentRecipePanel.isOpen()) {
            boolean handled = currentRecipePanel.charTyped(event.getCodePoint(), event.getModifiers());
            releaseBookmarkPinningForJeiTextInput(handled);
            return handled;
        }
        if (isOpen() && event.getScreen() == owner && scriptInsertPanel.isOpen()) {
            boolean handled = scriptInsertPanel.charTyped(event.getCodePoint(), event.getModifiers());
            releaseBookmarkPinningForJeiTextInput(handled);
            return handled;
        }
        if (isOpen() && event.getScreen() == owner && stageRemoveMode
                && stageSearchBox != null && stageSearchBox.isFocused()) {
            stageSearchBox.charTyped(event.getCodePoint(), event.getModifiers());
            return true;
        }
        if (isOpen() && event.getScreen() == owner && page == Page.TYPE_SELECT && typeSearchFocused) {
            return workshopChrome.charTyped(event.getCodePoint(), event.getModifiers());
        }
        if (isOpen() && event.getScreen() == owner && page == Page.EDIT
                && recipeIdBox != null && recipeIdBox.isFocused()) {
            recipeIdBox.charTyped(event.getCodePoint(), event.getModifiers());
            recipeId = recipeIdBox.getValue();
            return true;
        }
        if (isOpen() && event.getScreen() == owner && page == Page.EDIT) {
            EditBox focused = focusedEditorTextField();
            if (focused != null) {
                focused.charTyped(event.getCodePoint(), event.getModifiers());
                return true;
            }
        }
        releaseBookmarkPinningForJeiTextInput(false);
        if (!isOpen() || event.getScreen() != owner || page != Page.EDIT
                || (!idFocused && !timeFocused && !loopsFocused && !matterCannonWeightFocused
                && mekFieldFocused < 0 && lycheeFieldFocused < 0 && eidolonFieldFocused < 0 && ieFieldFocused < 0)) {
            return false;
        }
        char character = event.getCodePoint();
        if (!Character.isISOControl(character)) {
            boolean valid = loopsFocused ? Character.isDigit(character)
                    : matterCannonWeightFocused
                    ? Character.isDigit(character) || character == '.' && !matterCannonWeight.contains(".")
                    : mekFieldFocused >= 0 && isMekNumericField(mekFieldFocused)
                    ? Character.isDigit(character)
                    : lycheeFieldFocused >= 0 && isLycheeNumericField(lycheeFieldFocused)
                    ? Character.isDigit(character)
                    : eidolonFieldFocused >= 0 && isEidolonNumericField(eidolonFieldFocused)
                    ? Character.isDigit(character) || eidolonFieldFocused == 0 && character == '.'
                    && !eidolonFields[0].contains(".")
                    : ieFieldFocused >= 0 && isIeNumericField(ieFieldFocused)
                    ? Character.isDigit(character) || isIeDecimalField(ieFieldFocused) && character == '.'
                    && !ieFields[ieFieldFocused].contains(".")
                    : true;
            if (valid) {
                String value = focusedValue();
                setFocusedValue(value + character);
            }
        }
        return true;
    }

    private static void releaseBookmarkPinningForJeiTextInput(boolean handledLocally) {
        if (handledLocally) return;
        var jei = JeiCopyPlugin.runtime();
        if (jei != null && jei.getIngredientListOverlay().hasKeyboardFocus()) {
            JeiBookmarkPinning.releaseForJeiInteraction();
        }
    }

    private static void stageRecipe() {
        if (type == RecipeSnippetGenerator.Type.REMOVE) {
            startJeiRecipeSelection(JeiRecipeSelectionAction.REMOVE);
            return;
        }
        if (type == RecipeSnippetGenerator.Type.EXISTING) {
            status =PlayerText.tr("请在脚本插入页的“管理代码块”中编辑已写入的配方。");
            return;
        }
        try {
            int time = (!isCookingType() && !isMIMachineType() && !DieselRecipeCompatibility.supports(type)) || cookingTime.isBlank()
                    ? 200 : Integer.parseInt(cookingTime.trim());
            RegistryAccess registryAccess = Minecraft.getInstance().level != null
                    ? Minecraft.getInstance().level.registryAccess()
                    : Minecraft.getInstance().getConnection() != null
                    ? Minecraft.getInstance().getConnection().registryAccess()
                    : null;
            if (registryAccess == null) {
                status =PlayerText.tr("当前没有可用的物品注册表。");
                return;
            }
            int loops = type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY
                    ? Integer.parseInt(assemblyLoops.trim()) : 5;
            double cannonWeight = type == RecipeSnippetGenerator.Type.APPLIED_MATTER_CANNON
                    ? Double.parseDouble(matterCannonWeight.trim()) : 1.0;
            String fragment = RecipeSnippetGenerator.generateFragment(type, Arrays.asList(inputs), Arrays.asList(outputs),
                    outputChances, recipeId, time, heatLevel, assemblySteps, loops, cannonWeight,
                    mekFields, lycheeFields, eidolonFields, ieFields, miInputChances, registryAccess);
            int removedOldRecipeCount = 0;
            if (disableOldRecipe) {
                ItemStack target = oldRecipeTargetStack();
                ResourceLocation itemId = target.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(target.getItem());
                if (itemId == null || oldRecipeIdsToRemove.isEmpty()
                        || !itemId.toString().equals(oldRecipeTargetItemId)) {
                    status =PlayerText.tr("已开启禁用旧配方；请为当前目标物品在 JEI 中选择要移除的配方。");
                    return;
                }
                String removals = oldRecipeIdsToRemove.stream()
                        .map(id -> "event.remove({ id: '" + id + "' })")
                        .collect(java.util.stream.Collectors.joining("\n"));
                fragment = removals + "\n" + fragment;
                removedOldRecipeCount = oldRecipeIdsToRemove.size();
            }
            String explicitId = type == RecipeSnippetGenerator.Type.REMOVE ? "" : recipeId.trim();
            int duplicateIndex = explicitId.isEmpty() ? -1 : stagedRecipeIds.indexOf(explicitId);
            if (duplicateIndex >= 0 && duplicateIndex != editingStagedIndex) {
                status =PlayerText.tr("暂存区中已有相同的配方 ID，请更换或留空。");
                stageMessage =PlayerText.tr("配方 ID 重复");
                return;
            }
            RecipeEditorDraft draft = captureEditorDraft(registryAccess);
            String graphId = explicitId.isBlank() ? "kubejs_hand_copy:staged_" + (stagedRecipes.size() + 1) : explicitId;
            RecipeDependencyModel.Definition graphDefinition;
            try {
                graphDefinition = captureStagedGraph(graphId);
            } catch (RuntimeException exception) {
                graphDefinition = new RecipeDependencyModel.Definition(graphId, type.label(), List.of(), List.of(),
                        PlayerText.tr("无法生成物料预览；完整配方代码仍可查看。"));
            }
            boolean replacing = editingStagedIndex >= 0 && editingStagedIndex < stagedRecipes.size();
            if (replacing) {
                stagedRecipes.set(editingStagedIndex, fragment);
                stagedRecipeIds.set(editingStagedIndex, explicitId);
                stagedRecipeTypes.set(editingStagedIndex, type);
                stagedOriginalRecipeTypes.set(editingStagedIndex, "");
                stagedGraphDefinitions.set(editingStagedIndex, graphDefinition);
                stagedEditorDrafts.set(editingStagedIndex, draft);
            } else {
                stagedRecipes.add(fragment);
                stagedRecipeIds.add(explicitId);
                stagedRecipeTypes.add(type);
                stagedOriginalRecipeTypes.add("");
                stagedGraphDefinitions.add(graphDefinition);
                stagedEditorDrafts.add(draft);
            }
            editingStagedIndex = -1;
            invalidateStageSearchResults();
            clearRecipeSelections();
            if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY) {
                applyDefaultSequenceTransitionItem();
            }
            pendingEditorDraft = null;
            pendingEditorDraftEditingIndex = -1;
            pendingEditorDraftBaseFragment = "";
            editorDraftDirty = false;
            cachedStageLines = null;
            stageScroll = Math.max(0, stagePreviewLines(Minecraft.getInstance().font).size() - stageVisibleLines());
            stageMessage =replacing ? tr("editor.status.updated_short") : removedOldRecipeCount == 0 ? tr("editor.status.staged_short") : PlayerText.tr("已加入新配方，并禁用 %s 条旧配方", removedOldRecipeCount);
            status =replacing ? tr("editor.status.updated") : removedOldRecipeCount == 0 ? tr("editor.status.staged") : PlayerText.tr("新配方与旧配方移除语句已暂存；输入、输出和 ID 已清空。");
            saveStagedState();
        } catch (NumberFormatException exception) {
            status = switch (type) {
                case CREATE_SEQUENCED_ASSEMBLY -> PlayerText.tr("循环次数需要填写大于 0 的整数。");
                case APPLIED_MATTER_CANNON -> PlayerText.tr("物质炮弹药权重需要填写有效数字。");
                default -> PlayerText.tr("数值字段需要填写有效的整数。");
            };
        } catch (RuntimeException exception) {
            status =exception.getMessage() == null ? PlayerText.tr("无法生成此配方。") : exception.getMessage();
        }
    }

    private static void stageLoadedRecipe(CurrentRecipePanel.LoadedRecipe loaded) {
        String id = loaded.recipeId();
        if (id == null || id.isBlank()) {
            stageMessage =PlayerText.tr("读取的配方缺少 ID");
            return;
        }
        int index = stagedRecipeIds.indexOf(id);
        boolean replacing = index >= 0;
        if (replacing) {
            stagedRecipes.set(index, loaded.fragment());
            stagedRecipeTypes.set(index, RecipeSnippetGenerator.Type.EXISTING);
            stagedOriginalRecipeTypes.set(index, loaded.recipeType());
            stagedGraphDefinitions.set(index, loaded.definition());
            stagedEditorDrafts.set(index, null);
        } else {
            stagedRecipes.add(loaded.fragment());
            stagedRecipeIds.add(id);
            stagedRecipeTypes.add(RecipeSnippetGenerator.Type.EXISTING);
            stagedOriginalRecipeTypes.add(loaded.recipeType());
            stagedGraphDefinitions.add(loaded.definition());
            stagedEditorDrafts.add(null);
        }
        invalidateStageSearchResults();
        stagedCopyFilter = RecipeSnippetGenerator.Type.EXISTING;
        cachedStageLines = null;
        stageScroll = Math.max(0, stagePreviewLines(Minecraft.getInstance().font).size() - stageVisibleLines());
        stageMessage =replacing ? PlayerText.tr("已更新同 ID 的暂存修改") : PlayerText.tr("已暂存配方修改（保留原 ID）");
        saveStagedState();
    }

    public static void importScriptBlock(RecipeScriptBlocks.Block block) {
        if (block == null || block.code().isBlank()) {
            status =PlayerText.tr("所选脚本代码块为空，无法加入暂存区。");
            return;
        }
        String fragment = block.code();
        String recipeId = block.ids().isEmpty() ? "" : block.ids().getFirst();
        int existingIndex = recipeId.isBlank() ? stagedRecipes.indexOf(fragment) : stagedRecipeIds.indexOf(recipeId);
        if (existingIndex >= 0) {
            stagedRecipes.set(existingIndex, fragment);
            stagedRecipeTypes.set(existingIndex, RecipeSnippetGenerator.Type.EXISTING);
            stagedOriginalRecipeTypes.set(existingIndex, "脚本文件代码块");
            stagedGraphDefinitions.set(existingIndex, null);
            stagedEditorDrafts.set(existingIndex, null);
            stageListCursor = Math.max(0, filteredStageIndices().indexOf(existingIndex));
            stageMessage =PlayerText.tr("已更新暂存区中对应的脚本代码块");
        } else {
            stagedRecipes.add(fragment);
            stagedRecipeIds.add(recipeId);
            stagedRecipeTypes.add(RecipeSnippetGenerator.Type.EXISTING);
            stagedOriginalRecipeTypes.add("脚本文件代码块");
            stagedGraphDefinitions.add(null);
            stagedEditorDrafts.add(null);
            stageListCursor = Math.max(0, stagedRecipes.size() - 1);
            stageMessage =PlayerText.tr("已将脚本代码块加入暂存区");
        }
        stageRemoveMode = true;
        stageSearchQuery = "";
        if (stageSearchBox != null) stageSearchBox.setValue("");
        clearStageSearchFocus();
        stagedCopyFilter = RecipeSnippetGenerator.Type.EXISTING;
        stageRemoveScroll = 0;
        invalidateStageSearchResults();
        keepStageListCursorVisible(filteredStageIndices().size(), stageListVisibleRows());
        cachedStageLines = null;
        status =PlayerText.tr("所选脚本配方代码块已加入暂存列表，可排序、复制、还原或删除。");
        if (currentRecipePanel.isOpen()) currentRecipePanel.setStagedRecipes(recipeTreeStagedEntries());
        saveStagedState();
    }

    public static void importEditedScriptBlock(RecipeScriptBlocks.Block original, String editedCode) {
        if (original == null || editedCode == null || editedCode.isBlank()) {
            status =PlayerText.tr("编辑后的代码块为空，未加入暂存区。");
            return;
        }
        try {
            RecipeScriptBlocks.Block edited = RecipeScriptBlocks.fromEditedCode(editedCode, original.startLine());
            String oldId = original.ids().isEmpty() ? "" : original.ids().getFirst();
            String newId = edited.ids().isEmpty() ? "" : edited.ids().getFirst();
            int existingIndex = oldId.isBlank() ? stagedRecipes.indexOf(original.code()) : stagedRecipeIds.indexOf(oldId);
            if (existingIndex < 0 && !original.code().equals(edited.code())) {
                existingIndex = stagedRecipes.indexOf(original.code());
            }
            if (existingIndex >= 0) {
                stagedRecipes.set(existingIndex, edited.code());
                stagedRecipeIds.set(existingIndex, newId);
                stagedRecipeTypes.set(existingIndex, RecipeSnippetGenerator.Type.EXISTING);
                stagedOriginalRecipeTypes.set(existingIndex, "脚本文件代码块");
                stagedGraphDefinitions.set(existingIndex, null);
                stagedEditorDrafts.set(existingIndex, null);
                stageListCursor = Math.max(0, filteredStageIndices().indexOf(existingIndex));
                stageMessage =PlayerText.tr("已将编辑后的代码块放回暂存区");
            } else {
                stagedRecipes.add(edited.code());
                stagedRecipeIds.add(newId);
                stagedRecipeTypes.add(RecipeSnippetGenerator.Type.EXISTING);
                stagedOriginalRecipeTypes.add("脚本文件代码块");
                stagedGraphDefinitions.add(null);
                stagedEditorDrafts.add(null);
                stageListCursor = Math.max(0, stagedRecipes.size() - 1);
                stageMessage =PlayerText.tr("已将编辑后的代码块加入暂存区");
            }
            stageRemoveMode = true;
            stageSearchQuery = "";
            if (stageSearchBox != null) stageSearchBox.setValue("");
            clearStageSearchFocus();
            stagedCopyFilter = RecipeSnippetGenerator.Type.EXISTING;
            stageRemoveScroll = 0;
            invalidateStageSearchResults();
            keepStageListCursorVisible(filteredStageIndices().size(), stageListVisibleRows());
            cachedStageLines = null;
            status =PlayerText.tr("编辑后的配方代码块已放入左侧暂存区；脚本文件保持不变。");
            if (currentRecipePanel.isOpen()) currentRecipePanel.setStagedRecipes(recipeTreeStagedEntries());
            saveStagedState();
        } catch (RuntimeException exception) {
            status =PlayerText.tr("无法将代码块加入暂存区：%s", (exception.getMessage() == null
                    ? exception.getClass().getSimpleName() : exception.getMessage()));
        }
    }

    private static List<CurrentRecipePanel.StagedEntry> recipeTreeStagedEntries() {
        List<CurrentRecipePanel.StagedEntry> entries = new ArrayList<>();
        for (int index = 0; index < stagedRecipes.size(); index++) {
            RecipeSnippetGenerator.Type recipeType = stagedRecipeTypes.get(index);
            String originalType = stagedOriginalRecipeTypes.get(index);
            String mod = typeGroupTitle(typeGroupKey(recipeType));
            if (!originalType.isBlank()) {
                String namespace = originalType.contains(":") ? originalType.substring(0, originalType.indexOf(':')) : originalType;
                mod = switch (namespace) {
                    case "minecraft", "create", "mekanism", "lychee", "immersiveengineering" -> typeGroupTitle(namespace);
                    case "ae2" -> typeGroupTitle("applied");
                    case "eidolon_repraised" -> typeGroupTitle("eidolon");
                    case "ltxi" -> typeGroupTitle("ltxi");
                    case "ae2cs" -> typeGroupTitle("ae2cs");
                    case "botania" -> typeGroupTitle("botania");
                    default -> namespace;
                };
            }
            String id = stagedRecipeIds.get(index);
            String title = id.isBlank() ? PlayerText.tr("新增配方 #") + (index + 1) : id;
            String shownType = originalType.isBlank() ? recipeType.label()
                    : "脚本文件代码块".equals(originalType) ? PlayerText.tr(originalType) : originalType;
            entries.add(new CurrentRecipePanel.StagedEntry(title, mod,
                    shownType, stagedRecipes.get(index), id,
                    stagedGraphDefinitions.get(index)));
        }
        return entries;
    }

    private static RecipeDependencyModel.Definition captureStagedGraph(String graphId) {
        if (AdditionalRecipeCompatibility.supports(type)) {
            RegistryAccess registries = Minecraft.getInstance().level != null ? Minecraft.getInstance().level.registryAccess()
                    : Minecraft.getInstance().getConnection().registryAccess();
            var request = new NativeRecipeJson.Request(type, Arrays.asList(inputs), Arrays.asList(outputs), outputChances,
                    200, heatLevel, assemblySteps, 5, 1, mekFields, eidolonFields, ieFields, miInputChances, registries);
            return RecipeDependencyModel.fromJson(graphId, AdditionalRecipeCompatibility.spec(type).id(), AdditionalRecipeCompatibility.create(request));
        }
        List<RecipeDependencyModel.Material> required = new ArrayList<>();
        List<RecipeDependencyModel.Material> produced = new ArrayList<>();
        for (int index = 0; index < inputSlotCount(); index++) {
            if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY && index == 1) continue;
            if (inputs[index] == null) continue;
            boolean mineral = type == RecipeSnippetGenerator.Type.IE_MINERAL_MIX;
            (mineral ? produced : required).add(graphMaterial(inputs[index], mineral ? outputChances[index]
                    : isMIMachineType() ? miInputChances[index] : 1.0));
        }
        double sequenceWeightTotal = 0;
        if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY) {
            for (int index = 0; index < outputSlotCount(); index++) {
                if (outputs[index] != null) sequenceWeightTotal += Math.max(0, outputChances[index]);
            }
        }
        for (int index = 0; index < outputSlotCount(); index++) {
            if (outputs[index] == null) continue;
            double chance = outputChances[index];
            if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY && sequenceWeightTotal > 0) {
                // Create treats sequenced-assembly chances as relative weights. Normalize for the graph only.
                chance = Math.max(0, chance) / sequenceWeightTotal;
            }
            produced.add(graphMaterial(outputs[index], chance));
        }
        if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY) {
            for (SequencedAssemblyStep step : assemblySteps) {
                if (step.ingredient() != null) {
                    RecipeDependencyModel.Material material = graphMaterial(step.ingredient(), 1.0);
                    required.add(new RecipeDependencyModel.Material(material.kind(), material.id(), material.tag(),
                            material.amount() * Integer.parseInt(assemblyLoops), material.chance(),
                            material.alternatives(), material.constraint()));
                }
            }
        }
        switch (type) {
            case MEK_COMPRESSING, MEK_PURIFYING, MEK_INJECTING, MEK_METALLURGIC_INFUSING, MEK_CRYSTALLIZING ->
                    addGraphChemical(required, 0, 1);
            case MEK_CHEMICAL_INFUSING -> {
                addGraphChemical(required, 0, 1);
                addGraphChemical(required, 2, 3);
                addGraphChemical(produced, 4, 5);
            }
            case MEK_DISSOLUTION -> {
                addGraphChemical(required, 0, 1);
                addGraphChemical(produced, 4, 5);
            }
            case IE_COKE_OVEN -> produced.add(new RecipeDependencyModel.Material(RecipeDependencyModel.Kind.FLUID,
                    "immersiveengineering:creosote", false, Double.parseDouble(ieFields[1]), 1.0));
            default -> { }
        }
        String graphType = DieselRecipeCompatibility.supports(type) ? DieselRecipeCompatibility.recipeType(type)
                : MiAddRecipeCompatibility.supports(type) ? MiAddRecipeCompatibility.machineId(type) : type.label();
        RecipeDependencyModel.Definition merged = RecipeDependencyModel.fromMaterials(graphId, graphType, required, produced);
        return new RecipeDependencyModel.Definition(graphId, graphType, merged.inputs(), merged.outputs(),
                PlayerText.tr("展示配方物料关系；触发条件、工具和加工参数以配方代码为准。"));
    }

    private static RecipeDependencyModel.Material graphMaterial(HoveredIngredient ingredient, double chance) {
        if (ingredient.isFluid()) {
            FluidStack stack = ingredient.fluidStack();
            String constraint = stack.getComponentsPatch().isEmpty() ? "" : stack.getComponentsPatch().toString();
            return new RecipeDependencyModel.Material(RecipeDependencyModel.Kind.FLUID,
                    BuiltInRegistries.FLUID.getKey(stack.getFluid()).toString(), false, stack.getAmount(), chance, constraint);
        }
        if (ingredient.isTag()) {
            return new RecipeDependencyModel.Material(RecipeDependencyModel.Kind.ITEM,
                    ingredient.itemTag(), true, 1, chance);
        }
        ItemStack stack = ingredient.itemStack();
        String constraint = stack.getComponentsPatch().isEmpty() ? "" : stack.getComponentsPatch().toString();
        return new RecipeDependencyModel.Material(RecipeDependencyModel.Kind.ITEM,
                BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), false, stack.getCount(), chance, constraint);
    }

    private static void addGraphChemical(List<RecipeDependencyModel.Material> materials, int idField, int amountField) {
        String id = mekFields[idField].trim();
        if (id.isBlank()) return;
        boolean tag = id.startsWith("#");
        materials.add(new RecipeDependencyModel.Material(RecipeDependencyModel.Kind.CHEMICAL,
                tag ? id.substring(1) : id, tag, Double.parseDouble(mekFields[amountField]), 1.0));
    }

    private static void clearRecipeSelections() {
        Arrays.fill(inputs, null);
        Arrays.fill(outputs, null);
        Arrays.fill(outputChances, 1.0);
        clearMultiSlotSelection();
        clearInputTagPicker();
        assemblySteps.clear();
        assemblyStepScroll = 0;
        recipeId = "";
        if (recipeIdBox != null) recipeIdBox.setValue("");
        clearRecipeIdFocus();
        matterCannonWeight = "1.0";
        Arrays.fill(mekFields, "");
        mekFields[1] = "1";
        mekFields[3] = "1";
        mekFields[5] = "1";
        resetLycheeFields();
        resetEidolonFields();
        resetIeFields();
        clearRecipeInputFocus();
        pickingInput = -1;
        pickingOutput = -1;
        pickingAssemblyStep = -1;
        pickingLycheePredicate = -1;
        disableOldRecipe = false;
        selectingOldRecipe = false;
        jeiRecipeSelectionAction = JeiRecipeSelectionAction.NONE;
        jeiSelectionScreenSeen = false;
        oldRecipeSelectionPrompt = "";
        oldRecipeTargetSlot = -1;
        oldRecipeTargetItemId = "";
        oldRecipeIdsToRemove.clear();
        if (AdditionalRecipeCompatibility.supports(type)) AdditionalRecipeCompatibility.reset(type, ieFields, mekFields);
    }

    /** Create ships this incomplete item specifically for use as a sequenced-assembly transition. */
    private static void applyDefaultSequenceTransitionItem() {
        ResourceLocation id = ResourceLocation.tryParse("create:incomplete_precision_mechanism");
        if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
            inputs[1] = HoveredIngredient.item(new ItemStack(BuiltInRegistries.ITEM.get(id)));
        }
    }

    private static void clearMultiSlotSelection() {
        multiSelectedInputs.clear();
        multiSelectedOutputs.clear();
    }

    static void clearInputTagPicker() {
        selectingInputTag = false;
        inputTagOptions = List.of();
        inputTagTargetSlots.clear();
        inputTagPreview = ItemStack.EMPTY;
        inputTagScroll = 0;
    }

    static int inputTagVisibleRows() {
        return Math.min(8, inputTagOptions.size());
    }

    /** False when that paging control cannot move, including a list that already fits on one page. */
    static boolean inputTagPageButtonVisible(boolean next) {
        int rows = inputTagVisibleRows();
        return next ? inputTagScroll + rows < inputTagOptions.size() : inputTagScroll > 0;
    }

    static String inputTagPageLabel() {
        int rows = inputTagVisibleRows();
        if (inputTagOptions.isEmpty()) return "0–0/0";
        return (inputTagScroll + 1) + "–" + Math.min(inputTagOptions.size(), inputTagScroll + rows)
                + "/" + inputTagOptions.size();
    }

    static int inputTagPickerWidth(Screen screen) {
        return Math.min(330, Math.max(180, screenWidth(screen) - 16));
    }

    static int inputTagPickerHeight() {
        return 47 + inputTagVisibleRows() * 20 + 24;
    }

    private static boolean canPickInputTag() {
        if (!multiSelectedInputs.isEmpty()) {
            return multiSelectedInputs.stream().allMatch(RecipeCreatorOverlay::supportsInputTag);
        }
        return pickingOutput < 0 && pickingAssemblyStep < 0 && pickingInput >= 0
                && supportsInputTag(pickingInput);
    }

    private static boolean supportsInputTag(int index) {
        if (index < 0 || index >= inputSlotCount() || isFluidSlot(false, index)) return false;
        if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY && index == 1) return false;
        if (type == RecipeSnippetGenerator.Type.IE_METAL_PRESS && index == 1) return false;
        return type != RecipeSnippetGenerator.Type.IE_THERMOELECTRIC_SOURCE
                && type != RecipeSnippetGenerator.Type.PNEUMATIC_HEAT_PROPERTIES
                && type != RecipeSnippetGenerator.Type.PNEUMATIC_AMADRON;
    }

    private static boolean openInputTagPicker(ItemStack selectedItem) {
        if (selectedItem.isEmpty()) return false;
        inputTagTargetSlots.clear();
        if (!multiSelectedInputs.isEmpty()) inputTagTargetSlots.addAll(multiSelectedInputs);
        else if (pickingInput >= 0 && pickingInput < inputSlotCount() && !isFluidSlot(false, pickingInput)) {
            inputTagTargetSlots.add(pickingInput);
        }
        if (inputTagTargetSlots.isEmpty()) return false;
        for (int index : inputTagTargetSlots) {
            if (!supportsInputTag(index)) {
                clearInputTagPicker();
                status =PlayerText.tr("这个输入槽需要具体物品；物品标签不能用于该条件。");
                return true;
            }
        }
        inputTagOptions = selectedItem.getItemHolder().tags().map(TagKey::location)
                .distinct().sorted().toList();
        if (inputTagOptions.isEmpty()) {
            clearInputTagPicker();
            status =PlayerText.tr("这个物品不属于任何物品标签。");
            return true;
        }
        inputTagPreview = selectedItem.copyWithCount(1);
        inputTagScroll = 0;
        selectingInputTag = true;
        status =PlayerText.tr("选择一个输入物品标签；所选标签将写入目标输入槽。");
        return true;
    }

    static boolean handleInputTagPickerClick(Screen screen, double mouseX, double mouseY, int button) {
        int x = 8;
        int y = 48;
        int width = inputTagPickerWidth(screen);
        int height = inputTagPickerHeight();
        if (button == 1 || !inside(mouseX, mouseY, x, y, width, height)) {
            clearInputTagPicker();
            status =PlayerText.tr("已取消物品标签选择。");
            return true;
        }
        if (button != 0) return true;
        int rows = inputTagVisibleRows();
        int listY = y + 31;
        for (int visible = 0; visible < rows; visible++) {
            int rowY = listY + visible * 20;
            if (!inside(mouseX, mouseY, x + 5, rowY, width - 10, 19)) continue;
            int index = inputTagScroll + visible;
            if (index >= 0 && index < inputTagOptions.size()) {
                applyInputTag(inputTagOptions.get(index));
            }
            return true;
        }
        int footerY = y + height - 20;
        if (inputTagPageButtonVisible(false) && inside(mouseX, mouseY, x + 5, footerY, 54, 17)) {
            inputTagPrevPage();
            return true;
        }
        if (inputTagPageButtonVisible(true) && inside(mouseX, mouseY, x + width - 59, footerY, 54, 17)) {
            inputTagNextPage();
            return true;
        }
        return true;
    }

    private static void drawInputTagPicker(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        int x = 8;
        int y = 48;
        int width = inputTagPickerWidth(screen);
        int height = inputTagPickerHeight();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 7000);
        LdlibUiStyle.drawPanelBackground(graphics, x, y, width, height);
        graphics.drawString(font, PlayerText.tr("选择输入物品标签"), x + 7, y + 7, COLOR_ACCENT, false);
        String count = PlayerText.tr("%s 个标签", inputTagOptions.size());
        graphics.drawString(font, count, x + width - font.width(count) - 7, y + 7, COLOR_SECONDARY, false);
        graphics.fill(x + 5, y + 23, x + width - 5, y + 24, LdlibUiStyle.FRAME);
        int rows = inputTagVisibleRows();
        int listY = y + 31;
        for (int visible = 0; visible < rows; visible++) {
            int index = inputTagScroll + visible;
            if (index >= inputTagOptions.size()) break;
            int rowY = listY + visible * 20;
            boolean hovered = inside(mouseX, mouseY, x + 5, rowY, width - 10, 19);
            drawButtonBackground(graphics, x + 5, rowY, width - 10, 19, hovered);
            String label = "#" + inputTagOptions.get(index);
            graphics.drawString(font, clipped(font, label, width - 25), x + 10, rowY + 5,
                    hovered ? COLOR_ACCENT : COLOR_TEXT, false);
        }
        int footerY = y + height - 20;
        if (inputTagPageButtonVisible(false)) {
            drawButton(graphics, font, x + 5, footerY, 54, 17, PlayerText.tr("← 上页"), mouseX, mouseY, true);
        }
        drawCentered(font, graphics, inputTagPageLabel(), x + 62, footerY + 4, width - 124, COLOR_SECONDARY);
        if (inputTagPageButtonVisible(true)) {
            drawButton(graphics, font, x + width - 59, footerY, 54, 17, PlayerText.tr("下页 →"), mouseX, mouseY, true);
        }
        graphics.pose().popPose();
    }

    static void applyInputTag(ResourceLocation tag) {
        String tagId = tag.toString();
        for (int index : inputTagTargetSlots) {
            ItemStack preview = inputTagPreview.copyWithCount(1);
            inputs[index] = HoveredIngredient.tag(preview, tagId);
            if (isMIMachineType() || LtxRecipeCompatibility.supports(type)) miInputChances[index] = 1.0;
            if (RecipeSnippetGenerator.ieInputChance(type, index)) outputChances[index] = 1.0;
        }
        status =PlayerText.tr("已将物品标签 #%s 填入 %s 个输入槽。", tagId, inputTagTargetSlots.size());
        markEditorDraftDirty();
        clearInputTagPicker();
        clearMultiSlotSelection();
        pickingInput = pickingOutput = -1;
    }

    private static boolean hasMultiSlotSelection() {
        return !multiSelectedInputs.isEmpty() || !multiSelectedOutputs.isEmpty();
    }

    private static Set<Integer> multiSelection(boolean output) {
        return output ? multiSelectedOutputs : multiSelectedInputs;
    }

    private static boolean isSlotHighlighted(boolean output, int index) {
        return (output ? pickingOutput : pickingInput) == index || multiSelection(output).contains(index);
    }

    private static void toggleMultiSlotSelection(boolean output, int index) {
        Set<Integer> selected = multiSelection(output);
        boolean wasEmpty = selected.isEmpty();
        // A normal click only sets pickingInput/pickingOutput. The first Shift-click
        // has to keep that slot, or "click A, Shift-click B" fills only B.
        if (wasEmpty && conflictsWithPendingPick(output, index)) {
            status =PlayerText.tr("多选槽位必须都是同一种类型：物品或流体。");
            return;
        }
        if (output) multiSelectedInputs.clear();
        else multiSelectedOutputs.clear();
        if (!selected.isEmpty()) {
            int first = selected.iterator().next();
            if (isFluidSlot(output, first) != isFluidSlot(output, index)) {
                status =PlayerText.tr("多选槽位必须都是同一种类型：物品或流体。");
                return;
            }
        }
        if (wasEmpty) {
            int pending = output ? pickingOutput : pickingInput;
            if (pending != index && isSelectableSlot(output, pending)) selected.add(pending);
        }
        if (!selected.add(index)) selected.remove(index);
        pickingInput = pickingOutput = pickingAssemblyStep = pickingLycheePredicate = -1;
        if (output && wasEmpty) chooseOldRecipeTargetSlot(index);
        if (selected.isEmpty()) {
            status =PlayerText.tr("已取消多选。");
        } else {
            status =PlayerText.tr("已选 %s%s；点击 JEI 中的同类物品/流体即可批量填入。Shift+点击可继续多选。", selected.size(), (output ? PlayerText.tr(" 个输出槽") : PlayerText.tr(" 个输入槽")));
        }
    }

    private static boolean isSelectableSlot(boolean output, int index) {
        int count = output ? outputSlotCount() : inputSlotCount();
        return index >= 0 && index < count && isSupportedMiSlot(output, index);
    }

    /** The slot a normal click already chose, when it cannot share a multi-select with {@code index}. */
    private static boolean conflictsWithPendingPick(boolean output, int index) {
        int pending = output ? pickingOutput : pickingInput;
        if (pending == index || !isSelectableSlot(output, pending)) return false;
        return isFluidSlot(output, pending) != isFluidSlot(output, index);
    }

    private static boolean applyMultiSlotIngredient(Optional<ItemStack> item, Optional<FluidStack> fluid) {
        boolean output = !multiSelectedOutputs.isEmpty();
        Set<Integer> selected = multiSelection(output);
        int first = selected.iterator().next();
        boolean fluidSlot = isFluidSlot(output, first);
        if (fluidSlot && fluid.isPresent()) {
            FluidStack chosen = fluid.get().copy();
            if (chosen.getAmount() <= 1) chosen.setAmount(1000);
            for (int index : selected) {
                HoveredIngredient value = HoveredIngredient.fluid(chosen.copy());
                if (output) {
                    outputs[index] = value;
                    outputChances[index] = 1.0;
                } else {
                    inputs[index] = value;
                    if (isMIMachineType() || LtxRecipeCompatibility.supports(type)) miInputChances[index] = 1.0;
                    if (RecipeSnippetGenerator.ieInputChance(type, index)) outputChances[index] = 1.0;
                }
            }
            status =PlayerText.tr("已将所选流体填入 %s 个槽位；滚轮调整数量。", selected.size());
            markEditorDraftDirty();
        } else if (!fluidSlot && item.isPresent()) {
            ItemStack chosen = item.get().copy();
            for (int index : selected) {
                ItemStack stack = chosen.copy();
                if (!output) stack.setCount(1);
                HoveredIngredient value = HoveredIngredient.item(stack);
                if (output) {
                    outputs[index] = value;
                    outputChances[index] = 1.0;
                } else {
                    inputs[index] = value;
                    if (isMIMachineType() || LtxRecipeCompatibility.supports(type)) miInputChances[index] = 1.0;
                    if (RecipeSnippetGenerator.ieInputChance(type, index)) outputChances[index] = 1.0;
                }
            }
            status =PlayerText.tr("已将所选物品填入 %s 个槽位。", selected.size());
            markEditorDraftDirty();
        } else {
            status =fluidSlot ? PlayerText.tr("这些槽位需要流体，请从 JEI 选择流体。") : PlayerText.tr("这些槽位需要物品，请从 JEI 选择物品。");
            return true;
        }
        clearMultiSlotSelection();
        pickingInput = pickingOutput = -1;
        return true;
    }

    private static boolean isCookingType() {
        return type == RecipeSnippetGenerator.Type.SMELTING || type == RecipeSnippetGenerator.Type.BLASTING
                || type == RecipeSnippetGenerator.Type.SMOKING;
    }

    private static boolean isMekanismType() {
        return type.name().startsWith("MEK_");
    }

    private static boolean isEidolonType() {
        return type.name().startsWith("EIDOLON_");
    }

    private static boolean isIeType() {
        return RecipeSnippetGenerator.isImmersiveEngineering(type);
    }

    private static boolean isMIMachineType() {
        return RecipeSnippetGenerator.isModernIndustrialization(type) || MiAddRecipeCompatibility.supports(type);
    }

    private static boolean isPneumaticType() {
        return RecipeSnippetGenerator.isPneumaticCraft(type);
    }

    private static void resetMiFields() {
        Arrays.fill(ieFields, "");
        ieFields[0] = "32";
        if (MiAddRecipeCompatibility.supports(type)) { ieFields[1] = "0"; ieFields[2] = "1"; }
        else ieFields[5] = "below";
        cookingTime = "200";
        Arrays.fill(miInputChances, 1.0);
        ieFieldFocused = -1;
        timeFocused = false;
    }

    private static InputLayout inputLayout() {
        if (DieselRecipeCompatibility.supports(type) && DieselRecipeCompatibility.basin(type)) return InputLayout.BASIN;
        return switch (type) {
            case SHAPED -> InputLayout.CRAFTING_3X3;
            case SHAPELESS -> InputLayout.LIST9;
            case PNEUMATIC_PRESSURE_CHAMBER -> InputLayout.LIST9;
            case PNEUMATIC_FLUID_MIXER, PNEUMATIC_THERMO_PLANT -> InputLayout.TWO;
            case CREATE_COMPACTING, CREATE_MIXING, CREATE_BASIN -> InputLayout.BASIN;
            case CREATE_MECHANICAL -> InputLayout.CREATE_MECHANICAL_9X9;
            case CREATE_SEQUENCED_ASSEMBLY -> InputLayout.SEQUENCED_ASSEMBLY;
            case APPLIED_INSCRIBER_PRESS, APPLIED_INSCRIBER_INSCRIBE -> InputLayout.APPLIED_INSCRIBER;
            case APPLIED_TRANSFORM_FLUID -> InputLayout.APPLIED_TRANSFORM_FLUID;
            case APPLIED_TRANSFORM_EXPLOSION -> InputLayout.APPLIED_TRANSFORM_EXPLOSION;
            case EIDOLON_CRUCIBLE -> InputLayout.EIDOLON_CRUCIBLE;
            case EIDOLON_RITUAL_BRAZIER_COMMAND, EIDOLON_RITUAL_BRAZIER_CRAFTING,
                    EIDOLON_RITUAL_BRAZIER_LOCATION, EIDOLON_RITUAL_BRAZIER_SUMMONING -> InputLayout.EIDOLON_RITUAL;
            case EIDOLON_WORKTABLE -> InputLayout.EIDOLON_WORKTABLE;
            case SMITHING -> InputLayout.SMITHING;
            case MEK_COMBINING, LYCHEE_ANVIL_CRAFTING, LYCHEE_BLOCK_CLICKING,
                    LYCHEE_BLOCK_INTERACTING, LYCHEE_ITEM_INSIDE -> InputLayout.TWO;
            case LYCHEE_BLOCK_CRUSHING, LYCHEE_ITEM_EXPLODING, LYCHEE_LIGHTNING_CHANNELING -> InputLayout.LIST9;
            default -> InputLayout.SINGLE;
        };
    }

    private static boolean isGridLayout(InputLayout layout) {
        return layout == InputLayout.CRAFTING_3X3 || layout == InputLayout.CREATE_MECHANICAL_9X9
                || layout == InputLayout.LIST9 || layout == InputLayout.BASIN
                || layout == InputLayout.APPLIED_TRANSFORM_FLUID || layout == InputLayout.APPLIED_TRANSFORM_EXPLOSION;
    }

    private static boolean supportsFluids() {
        return type == RecipeSnippetGenerator.Type.CREATE_COMPACTING || type == RecipeSnippetGenerator.Type.CREATE_MIXING
                || type == RecipeSnippetGenerator.Type.CREATE_BASIN;
    }

    private static boolean hasCreateFluidOutputs() {
        return supportsFluids() && outputSlotCount() == 6;
    }

    private static boolean usesFluidInput() {
        if (AdditionalRecipeCompatibility.supports(type)) return !AdditionalRecipeCompatibility.spec(type).fluidIn().isEmpty();
        return DieselRecipeCompatibility.supports(type) && DieselRecipeCompatibility.fluidInputs(type) > 0
                || supportsFluids() || isMIMachineType() && RecipeSnippetGenerator.miSupportsFluidInput(type)
                || type == RecipeSnippetGenerator.Type.APPLIED_TRANSFORM_FLUID
                || isPneumaticType() && switch (type) {
                    case PNEUMATIC_FLUID_MIXER, PNEUMATIC_REFINERY, PNEUMATIC_THERMO_PLANT,
                            PNEUMATIC_HEAT_FRAME_COOLING, PNEUMATIC_AMADRON, PNEUMATIC_FUEL_QUALITY -> true;
                    default -> false;
                }
                || isIeType() && switch (type) {
                    case IE_BOTTLING_MACHINE, IE_CLOCHE, IE_GENERATOR_FUEL, IE_MIXER, IE_REFINERY -> true;
                    default -> false;
                };
    }

    private static String heatConditionLabel() {
        String key = heatLevel == 0 ? "none" : heatLevel == 1 ? "heated" : "superheated";
        String fallback = heatLevel == 0 ? PlayerText.tr("无需加热") : heatLevel == 1 ? PlayerText.tr("加热") : PlayerText.tr("超级加热");
        return Component.translatableWithFallback("create.recipe.heat_requirement." + key, fallback).getString();
    }

    private static boolean isCreateProcessingType() {
        if (AdditionalRecipeCompatibility.supports(type)) return type.name().startsWith("CREATE_");
        if (DieselRecipeCompatibility.supports(type)) return true;
        return switch (type) {
            case CREATE_PRESSING, CREATE_COMPACTING, CREATE_MIXING, CREATE_BASIN, CREATE_CRUSHING,
                    CREATE_SEQUENCED_ASSEMBLY,
                    CREATE_CUTTING, CREATE_MILLING, CREATE_SPLASHING -> true;
            default -> false;
        };
    }

    private static boolean supportsSizedItemInput() {
        if (Ae2csRecipeCompatibility.supports(type)) return true;
        if (LtxRecipeCompatibility.supports(type)) return true;
        if (AdditionalRecipeCompatibility.supports(type)) return type.name().startsWith("MEK_");
        return isMIMachineType()
                || isPneumaticType() && switch (type) {
                    case PNEUMATIC_PRESSURE_CHAMBER, PNEUMATIC_EXPLOSION_CRAFTING,
                            PNEUMATIC_ASSEMBLY_DRILL, PNEUMATIC_ASSEMBLY_LASER,
                            PNEUMATIC_THERMO_PLANT, PNEUMATIC_AMADRON -> true;
                    default -> false;
                }
                || isCreateProcessingType() && type != RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY;
    }

    private static boolean isFluidSlot(boolean output, int index) {
        if (AdditionalRecipeCompatibility.supports(type)) return (output ? AdditionalRecipeCompatibility.spec(type).fluidOut() : AdditionalRecipeCompatibility.spec(type).fluidIn()).contains(index);
        if (DieselRecipeCompatibility.supports(type)) return DieselRecipeCompatibility.fluidSlot(type, output, index);
        if (MiAddRecipeCompatibility.supports(type)) return index >= 16 && index < 32;
        if (isMIMachineType()) return index >= 9 && index < 13;
        if (isIeType()) return RecipeSnippetGenerator.ieFluidSlot(output, type, index);
        if (isPneumaticType()) {
            return switch (type) {
                case PNEUMATIC_FLUID_MIXER -> output ? index == 1 : index < 2;
                case PNEUMATIC_REFINERY -> true;
                case PNEUMATIC_THERMO_PLANT -> index == 0;
                case PNEUMATIC_HEAT_FRAME_COOLING -> !output && index == 0 && Boolean.parseBoolean(ieFields[22]);
                case PNEUMATIC_FUEL_QUALITY -> !output;
                case PNEUMATIC_AMADRON -> Boolean.parseBoolean(ieFields[output ? 23 : 22]);
                default -> false;
            };
        }
        if (!output && type == RecipeSnippetGenerator.Type.APPLIED_TRANSFORM_FLUID) return index == 9;
        return supportsFluids() && (output ? index >= 4 : index >= 9);
    }

    private static boolean isSupportedMiSlot(boolean output, int index) {
        if (AdditionalRecipeCompatibility.supports(type)) return true;
        if (MiAddRecipeCompatibility.supports(type)) return index >= 0 && index < 32;
        if (!isMIMachineType()) return true;
        if (index < 9) {
            return output ? RecipeSnippetGenerator.miSupportsItemOutput(type)
                    : RecipeSnippetGenerator.miSupportsItemInput(type);
        }
        if (index < 13) {
            return output ? RecipeSnippetGenerator.miSupportsFluidOutput(type)
                    : RecipeSnippetGenerator.miSupportsFluidInput(type);
        }
        return false;
    }

    private static int inputSlotCount() {
        if (AdditionalRecipeCompatibility.supports(type)) return AdditionalRecipeCompatibility.spec(type).inputs();
        if (MiAddRecipeCompatibility.supports(type)) return 32;
        if (isMIMachineType()) return 13;
        return visibleInputCount(type);
    }

    private static int visibleInputCount(RecipeSnippetGenerator.Type recipeType) {
        if (AdditionalRecipeCompatibility.supports(recipeType)) return AdditionalRecipeCompatibility.spec(recipeType).inputs();
        if (DieselRecipeCompatibility.supports(recipeType)) return DieselRecipeCompatibility.slots(recipeType, false);
        if (MiAddRecipeCompatibility.supports(recipeType)) return 32;
        return switch (recipeType) {
            case SHAPED, SHAPELESS -> 9;
            case CREATE_COMPACTING, CREATE_MIXING, CREATE_BASIN -> 11;
            case CREATE_MECHANICAL -> 81;
            case CREATE_SEQUENCED_ASSEMBLY -> 2;
            case SMITHING -> 3;
            case MEK_COMBINING -> 2;
            case MEK_CHEMICAL_INFUSING, MEK_CRYSTALLIZING -> 0;
            case MEK_DISSOLUTION, MEK_ENERGY_CONVERSION -> 1;
            case APPLIED_CHARGER, APPLIED_ENTROPY_HEAT, APPLIED_ENTROPY_COOL, APPLIED_MATTER_CANNON -> 1;
            case APPLIED_INSCRIBER_PRESS -> 2;
            case APPLIED_INSCRIBER_INSCRIBE -> 3;
            case APPLIED_TRANSFORM_FLUID -> 10;
            case APPLIED_TRANSFORM_EXPLOSION -> 9;
            case LYCHEE_ANVIL_CRAFTING -> 2;
            case LYCHEE_BLOCK_CLICKING, LYCHEE_BLOCK_INTERACTING, LYCHEE_ITEM_INSIDE -> 2;
            case LYCHEE_ITEM_EXPLODING, LYCHEE_LIGHTNING_CHANNELING -> 9;
            case LYCHEE_BLOCK_CRUSHING -> 9;
            case LYCHEE_ITEM_BURNING -> 1;
            case LYCHEE_BLOCK_EXPLODING, LYCHEE_DRIPSTONE_DRIPPING,
                    LYCHEE_RANDOM_BLOCK_TICKING -> 0;
            case EIDOLON_CRUCIBLE -> 12;
            case EIDOLON_ATHAME_FORAGING -> 1;
            case EIDOLON_RITUAL_BRAZIER_COMMAND, EIDOLON_RITUAL_BRAZIER_CRAFTING,
                    EIDOLON_RITUAL_BRAZIER_LOCATION, EIDOLON_RITUAL_BRAZIER_SUMMONING -> 17;
            case EIDOLON_WORKTABLE -> 13;
            case IE_ALLOY, IE_METAL_PRESS -> 2;
            case IE_ARC_FURNACE -> 7;
            case IE_BLAST_FURNACE_FUEL, IE_BLAST_FURNACE, IE_COKE_OVEN,
                    IE_CRUSHER, IE_FERMENTER, IE_FERTILIZER, IE_SAWMILL, IE_SQUEEZER -> 1;
            case IE_BLUEPRINT -> 9;
            case IE_BOTTLING_MACHINE -> 5;
            case IE_CLOCHE -> 3;
            case IE_GENERATOR_FUEL -> 4;
            case IE_MINERAL_MIX -> 12;
            case IE_MIXER -> 7;
            case IE_REFINERY -> 3;
            case PNEUMATIC_PRESSURE_CHAMBER -> 9;
            case PNEUMATIC_FLUID_MIXER, PNEUMATIC_THERMO_PLANT -> 2;
            case PNEUMATIC_EXPLOSION_CRAFTING, PNEUMATIC_ASSEMBLY_DRILL,
                    PNEUMATIC_ASSEMBLY_LASER, PNEUMATIC_REFINERY,
                    PNEUMATIC_HEAT_FRAME_COOLING, PNEUMATIC_AMADRON,
                    PNEUMATIC_FUEL_QUALITY, PNEUMATIC_HEAT_PROPERTIES -> 1;
            case REMOVE -> 0;
            default -> 1;
        };
    }

    private static int gridSize() {
        return inputLayout() == InputLayout.CREATE_MECHANICAL_9X9 ? 9 : 3;
    }

    private static int ieInputSlotX(int index) {
        return switch (type) {
            case IE_ARC_FURNACE -> index == 0 ? left + 24 : left + 78 + ((index - 1) % 3) * 32;
            case IE_BLUEPRINT -> left + 24 + (index % 3) * 32;
            case IE_BOTTLING_MACHINE -> index == 4 ? left + 30 : left + 84 + (index % 2) * 32;
            case IE_CLOCHE -> left + 24 + index * 46;
            case IE_GENERATOR_FUEL -> left + 24 + index * 32;
            case IE_MINERAL_MIX -> index < 6
                    ? left + 24 + (index % 3) * 32
                    : left + 138 + ((index - 6) % 3) * 32;
            case IE_MIXER -> index == 0 ? left + 24 : left + 74 + ((index - 1) % 3) * 32;
            case IE_REFINERY -> left + 24 + index * 46;
            case IE_ALLOY, IE_METAL_PRESS -> left + 24 + index * 54;
            default -> left + 80;
        };
    }

    private static int ieInputSlotY(int index) {
        return switch (type) {
            case IE_ARC_FURNACE -> index == 0 ? top + 132 : top + 100 + ((index - 1) / 3) * 32;
            case IE_BLUEPRINT -> top + 100 + (index / 3) * 32;
            case IE_BOTTLING_MACHINE -> index == 4 ? top + 132 : top + 100 + (index / 2) * 32;
            case IE_CLOCHE, IE_GENERATOR_FUEL, IE_REFINERY, IE_ALLOY, IE_METAL_PRESS -> top + 132;
            case IE_MINERAL_MIX -> top + 100 + ((index % 6) / 3) * 32;
            case IE_MIXER -> index == 0 ? top + 132 : top + 100 + ((index - 1) / 3) * 32;
            default -> top + 132;
        };
    }

    private static int inputSlotX(int index) {
        if (BotaniaRecipeCompatibility.grid(type)) return left + 24 + (index % 8) * 30;
        if (LtxRecipeCompatibility.supports(type)) return LtxRecipeCompatibility.inputSlotX(type, index, left);
        if (AdditionalRecipeCompatibility.supports(type)) {
            if (inputSlotCount() == 17) return left + (index == 0 ? 24 : 82 + ((index - 1) % 8 % 4) * 32);
            return left + (inputSlotCount() == 1 ? formWidth() / 4 - inputSlotSize() / 2 : 36 + index * 60);
        }
        if (isVanillaCraftingGrid()) return left + craftingGridLayout().inputX(index);
        if (MiAddRecipeCompatibility.supports(type)) return left + 10 + (index / 16) * 96 + (index % 4) * 23;
        if (isMIMachineType()) {
            return left + machineSlotLayout().x(false, index);
        }
        if (isIeType()) return ieInputSlotX(index);
        return switch (inputLayout()) {
            case CRAFTING_3X3, CREATE_MECHANICAL_9X9, LIST9 -> left + 24 + (index % gridSize()) * gridStep();
            case BASIN -> index < 9 ? left + 24 + (index % 3) * gridStep() : left + 146;
            case APPLIED_TRANSFORM_FLUID -> index == 9 ? left + 142 : left + 24 + (index % 3) * gridStep();
            case APPLIED_TRANSFORM_EXPLOSION -> left + 24 + (index % 3) * gridStep();
            case EIDOLON_CRUCIBLE -> left + 54 + (index % 3) * 32;
            case EIDOLON_RITUAL -> index == 0 ? left + 24
                    : index < 9 ? left + 82 + ((index - 1) % 4) * 32
                    : left + 82 + ((index - 9) % 4) * 32;
            case EIDOLON_WORKTABLE -> index < 9
                    ? left + 24 + (index % 3) * 32 : left + 136 + (index - 9) * 32;
            case APPLIED_INSCRIBER, SMITHING -> left + 36 + index * 54;
            case SEQUENCED_ASSEMBLY -> left + 50 + index * 76;
            case SINGLE -> left + formWidth() / 4 - inputSlotSize() / 2;
            case TWO -> left + 64 + index * 68;
        };
    }

    private static int inputSlotY(int index) {
        if (BotaniaRecipeCompatibility.grid(type)) return top + 100 + (index / 8) * 30;
        if (LtxRecipeCompatibility.supports(type)) return LtxRecipeCompatibility.inputSlotY(type, index, top);
        if (AdditionalRecipeCompatibility.supports(type)) return top + (inputSlotCount() == 17
                ? index == 0 ? 145 : index < 9 ? 124 + (index - 1) / 4 * 32 : 208 + (index - 9) / 4 * 32
                : 160 - inputSlotSize() / 2);
        if (isVanillaCraftingGrid()) return top + craftingGridLayout().inputY(index);
        if (MiAddRecipeCompatibility.supports(type)) return top + 102 + ((index % 16) / 4) * 24;
        if (isMIMachineType()) {
            return top + machineSlotLayout().y(index);
        }
        if (isIeType()) return ieInputSlotY(index);
        return switch (inputLayout()) {
            case CRAFTING_3X3, CREATE_MECHANICAL_9X9, LIST9 -> gridSlotTop() + (index / gridSize()) * gridStep();
            case BASIN -> index < 9 ? gridSlotTop() + (index / 3) * gridStep() : top + 132 + (index - 9) * (slotSize() + 4);
            case APPLIED_TRANSFORM_FLUID -> index == 9 ? top + 132 : gridSlotTop() + (index / 3) * gridStep();
            case APPLIED_TRANSFORM_EXPLOSION -> gridSlotTop() + (index / 3) * gridStep();
            case EIDOLON_CRUCIBLE -> top + 100 + (index / 3) * 42;
            case EIDOLON_RITUAL -> index == 0 ? top + 145
                    : index < 9 ? top + 129 + ((index - 1) / 4) * 32
                    : top + 212 + ((index - 9) / 4) * 32;
            case EIDOLON_WORKTABLE -> index < 9
                    ? top + 111 + (index / 3) * 32 : top + 111;
            case APPLIED_INSCRIBER, SEQUENCED_ASSEMBLY, SINGLE, TWO, SMITHING -> outputGroupCenterY() - inputSlotSize() / 2;
        };
    }

    private static int outputSlotY(int index) {
        if (AdditionalRecipeCompatibility.supports(type)) {
            int rows = (outputSlotCount() + outputColumns() - 1) / outputColumns();
            int height = rows * outputSlotSize() + Math.max(0, rows - 1) * 4;
            return top + 160 - height / 2 + index / outputColumns() * (outputSlotSize() + 4);
        }
        if (hasCreateFluidOutputs()) {
            int row = index >= 4 ? index - 4 : index / 2;
            int height = outputSlotSize() * 2 + 4;
            return top + 160 - height / 2 + row * (outputSlotSize() + 4);
        }
        if (isVanillaCraftingGrid()) return top + craftingGridLayout().outputY();
        if (MiAddRecipeCompatibility.supports(type)) return top + 102 + ((index % 16) / 4) * 24;
        if (isMIMachineType()) {
            return top + machineSlotLayout().y(index);
        }
        if (outputSlotCount() > 1) {
            int rows = (outputSlotCount() + outputColumns() - 1) / outputColumns();
            int height = rows * outputSlotSize() + (rows - 1) * 4;
            return outputGroupCenterY() - height / 2 + (index / outputColumns()) * (outputSlotSize() + 4);
        }
        if (isGridLayout(inputLayout())) return outputGroupCenterY() - outputSlotSize() / 2;
        return outputGroupCenterY() - outputSlotSize() / 2;
    }

    private static int outputSlotX(int index) {
        if (AdditionalRecipeCompatibility.supports(type)) {
            int columns = Math.min(outputColumns(), Math.max(1, outputSlotCount()));
            int width = columns * outputSlotSize() + (columns - 1) * 4;
            return left + formWidth() - 24 - width + index % columns * (outputSlotSize() + 4);
        }
        if (hasCreateFluidOutputs()) {
            int columns = 3;
            int width = columns * outputSlotSize() + (columns - 1) * 4;
            int column = index >= 4 ? 2 : index % 2;
            return left + formWidth() - 24 - width + column * (outputSlotSize() + 4);
        }
        if (isVanillaCraftingGrid()) return left + craftingGridLayout().outputX();
        if (MiAddRecipeCompatibility.supports(type)) return left + formWidth() - 198 + (index / 16) * 96 + (index % 4) * 23;
        if (isMIMachineType()) {
            return left + machineSlotLayout().x(true, index);
        }
        if (outputSlotCount() == 1) return inputLayout() == InputLayout.SINGLE && !isIeType()
                ? left + formWidth() * 3 / 4 - outputSlotSize() / 2 : left + formWidth() - 24 - outputSlotSize();
        int width = outputColumns() * outputSlotSize() + (outputColumns() - 1) * 4;
        return left + formWidth() - 24 - width + (index % outputColumns()) * (outputSlotSize() + 4);
    }

    private static int outputSlotCount() {
        if (AdditionalRecipeCompatibility.supports(type)) return AdditionalRecipeCompatibility.spec(type).outputs();
        if (DieselRecipeCompatibility.supports(type)) return DieselRecipeCompatibility.slots(type, true);
        if (MiAddRecipeCompatibility.supports(type)) return 32;
        if (isMIMachineType()) return 13;
        return switch (type) {
            case CREATE_PRESSING -> 2;
            case CREATE_SEQUENCED_ASSEMBLY -> 12;
            case CREATE_CUTTING, CREATE_MILLING -> 4;
            case CREATE_COMPACTING, CREATE_MIXING, CREATE_BASIN -> 6;
            case CREATE_CRUSHING -> 7;
            case CREATE_SPLASHING -> 12;
            case MEK_SAWING -> 2;
            case LYCHEE_ANVIL_CRAFTING -> 1;
            case LYCHEE_BLOCK_CLICKING, LYCHEE_BLOCK_CRUSHING, LYCHEE_BLOCK_EXPLODING,
                    LYCHEE_BLOCK_INTERACTING, LYCHEE_DRIPSTONE_DRIPPING, LYCHEE_ITEM_BURNING,
                    LYCHEE_ITEM_EXPLODING, LYCHEE_ITEM_INSIDE, LYCHEE_LIGHTNING_CHANNELING,
                    LYCHEE_RANDOM_BLOCK_TICKING -> 12;
            case APPLIED_MATTER_CANNON, EIDOLON_RITUAL_BRAZIER_COMMAND,
                    EIDOLON_RITUAL_BRAZIER_LOCATION, EIDOLON_RITUAL_BRAZIER_SUMMONING -> 0;
            case IE_BLAST_FURNACE_FUEL, IE_FERTILIZER, IE_GENERATOR_FUEL, IE_MINERAL_MIX -> 0;
            case PNEUMATIC_PRESSURE_CHAMBER, PNEUMATIC_EXPLOSION_CRAFTING -> 9;
            case PNEUMATIC_FLUID_MIXER, PNEUMATIC_THERMO_PLANT -> 2;
            case PNEUMATIC_REFINERY -> 4;
            case PNEUMATIC_FUEL_QUALITY, PNEUMATIC_HEAT_PROPERTIES -> 0;
            case IE_ARC_FURNACE -> 9;
            case IE_CLOCHE -> 6;
            case IE_BOTTLING_MACHINE -> 4;
            case IE_CRUSHER -> 5;
            case IE_FERMENTER, IE_SQUEEZER, IE_BLAST_FURNACE -> 2;
            case IE_SAWMILL -> 10;
            default -> 1;
        };
    }

    private static int outputColumns() {
        if (AdditionalRecipeCompatibility.supports(type)) return outputSlotCount() > 9 ? 4 : outputSlotCount() > 4 ? 3 : Math.max(1, outputSlotCount());
        if (DieselRecipeCompatibility.supports(type) && outputSlotCount() > 1) return 3;
        return switch (type) {
            case CREATE_CRUSHING, CREATE_SPLASHING, CREATE_SEQUENCED_ASSEMBLY,
                    LYCHEE_BLOCK_CLICKING, LYCHEE_BLOCK_CRUSHING, LYCHEE_BLOCK_EXPLODING,
                    LYCHEE_BLOCK_INTERACTING, LYCHEE_DRIPSTONE_DRIPPING, LYCHEE_ITEM_BURNING,
                    LYCHEE_ITEM_EXPLODING, LYCHEE_ITEM_INSIDE, LYCHEE_LIGHTNING_CHANNELING,
                    LYCHEE_RANDOM_BLOCK_TICKING -> 4;
            case PNEUMATIC_PRESSURE_CHAMBER, PNEUMATIC_EXPLOSION_CRAFTING, PNEUMATIC_REFINERY -> 4;
            case CREATE_COMPACTING, CREATE_MIXING, CREATE_BASIN -> 3;
            case IE_ARC_FURNACE, IE_CLOCHE, IE_CRUSHER, IE_SAWMILL -> 4;
            case IE_BOTTLING_MACHINE -> 2;
            default -> 2;
        };
    }

    private static int outputSlotSize() {
        if (AdditionalRecipeCompatibility.supports(type)) return outputSlotCount() > 4 ? 28 : outputSlotCount() > 1 ? 32 : 48;
        if (hasCreateFluidOutputs()) return 36;
        if (isVanillaCraftingGrid()) return craftingGridLayout().slotSize();
        if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY) return 30;
        if (MiAddRecipeCompatibility.supports(type)) return miAddSlotSize();
        if (isMIMachineType()) return machineSlotLayout().size();
        return outputSlotCount() == 1 ? 48 : outputSlotCount() <= 4 ? 36 : 32;
    }

    private static int parameterSlotReserveTop() {
        if (isLycheeType() || isIeType() || isPneumaticType()) return top + 206;
        return 0;
    }

    private static int outputGroupCenterY() {
        if (isVanillaCraftingGrid()) return top + craftingGridLayout().centerY();
        if (inputLayout() == InputLayout.CREATE_MECHANICAL_9X9) return top + 189;
        if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY) {
            int rows = (outputSlotCount() + outputColumns() - 1) / Math.max(1, outputColumns());
            int outputHeight = rows * outputSlotSize() + Math.max(0, rows - 1) * 4;
            int blockHeight = Math.max(outputHeight, inputSlotSize());
            // Keep the IO group above the "选择默认" control at top+176.
            return top + 174 - (blockHeight + 1) / 2;
        }
        int reserveTop = parameterSlotReserveTop();
        if (reserveTop > 0 && outputSlotCount() > 1) {
            int rows = (outputSlotCount() + outputColumns() - 1) / Math.max(1, outputColumns());
            int outputHeight = rows * outputSlotSize() + Math.max(0, rows - 1) * 4;
            int defaultCenter = top + 160;
            int lastBottom = defaultCenter + outputHeight / 2;
            if (lastBottom > reserveTop) {
                return reserveTop - outputHeight / 2;
            }
        }
        return top + 160;
    }

    private static int inputOutputArrowX() {
        if (isVanillaCraftingGrid()) return left + craftingGridLayout().arrowX();
        int inputRight = left + 16;
        for (int index = 0; index < inputSlotCount(); index++) inputRight = Math.max(inputRight, inputSlotX(index) + inputSlotSize());
        int outputLeft = outputSlotCount() == 0 ? left + formWidth() - 24 : outputSlotX(0);
        return (inputRight + outputLeft) / 2;
    }

    private static int slotSize() {
        if (isVanillaCraftingGrid()) return craftingGridLayout().slotSize();
        return inputLayout() == InputLayout.CREATE_MECHANICAL_9X9 ? 18 : 36;
    }

    private static boolean isVanillaCraftingGrid() {
        return type == RecipeSnippetGenerator.Type.SHAPED || type == RecipeSnippetGenerator.Type.SHAPELESS;
    }

    private static MachineSlotLayout machineSlotLayout() {
        return MachineSlotLayout.forWidth(formWidth());
    }

    private static int minimumEditorHeight() {
        if (page == Page.EDIT && AdditionalRecipeCompatibility.supports(type)) return AdditionalRecipeCompatibility.minimumHeight(type);
        if (page == Page.EDIT && isMIMachineType() && !MiAddRecipeCompatibility.supports(type)) {
            return Math.max(450, machineSlotLayout().minimumHeight());
        }
        return MIN_HEIGHT;
    }

    private static CraftingGridLayout craftingGridLayout() {
        return CraftingGridLayout.forWidth(formWidth());
    }

    private static int inputSlotSize() {
        if (AdditionalRecipeCompatibility.supports(type)) return inputSlotCount() > 2 ? 28 : inputSlotCount() > 1 ? 32 : 40;
        if (MiAddRecipeCompatibility.supports(type)) return miAddSlotSize();
        if (isMIMachineType()) return machineSlotLayout().size();
        if (isIeType()) return 28;
        return switch (inputLayout()) {
            case EIDOLON_CRUCIBLE, EIDOLON_RITUAL, EIDOLON_WORKTABLE -> 28;
            case SINGLE -> 48;
            case TWO -> 36;
            default -> slotSize();
        };
    }

    private static int miAddSlotSize() {
        // MiAdd uses a fixed 23x24 pitch in its 4x4 grids.
        return 22;
    }

    private static int gridStep() {
        return isVanillaCraftingGrid() ? craftingGridLayout().step() : slotSize() + (slotSize() == 18 ? 2 : 4);
    }

    private static int gridExtent() {
        return gridSize() * slotSize() + (gridSize() - 1) * (gridStep() - slotSize());
    }

    private static int gridFrameY() {
        int base = top + (isVanillaCraftingGrid() || inputLayout() == InputLayout.CREATE_MECHANICAL_9X9 ? 94 : 90);
        int reserve = parameterSlotReserveTop();
        if (reserve <= 0) {
            return base;
        }
        int lastBottom = base + 6 + gridExtent();
        return lastBottom > reserve ? base - (lastBottom - reserve) : base;
    }

    private static int gridSlotTop() {
        return gridFrameY() + 6;
    }

    static List<TypeGroupLayout> typeGroupLayouts() {
        Map<String, List<RecipeSnippetGenerator.Type>> grouped = new LinkedHashMap<>();
        String query = typeSearch.trim().toLowerCase(Locale.ROOT);
        boolean favoritesQuery = !query.isEmpty()
                && ("收藏".contains(query) || "favorites".contains(query));
        List<RecipeSnippetGenerator.Type> favorites = favoriteRecipeTypes.stream()
                .filter(RecipeSnippetGenerator.Type::isAvailable)
                .filter(recipeType -> query.isEmpty() || favoritesQuery || matchesTypeSearch(recipeType, query))
                .toList();
        if (!favorites.isEmpty() && (favoritesOnly || query.isEmpty() || favoritesQuery)) {
            grouped.put("favorites", new ArrayList<>(favorites));
        }
        boolean recentQuery = !query.isEmpty() && ("最近使用".contains(query) || "recent".contains(query));
        List<RecipeSnippetGenerator.Type> recent = recentRecipeTypes.stream()
                .filter(RecipeSnippetGenerator.Type::isAvailable)
                .filter(recipeType -> query.isEmpty() || recentQuery || matchesTypeSearch(recipeType, query))
                .toList();
        if (!favoritesOnly && !recent.isEmpty() && (query.isEmpty() || recentQuery || !favoritesQuery)) {
            grouped.put("recent", new ArrayList<>(recent));
        }
        if (!favoritesOnly) {
            for (RecipeSnippetGenerator.Type recipeType : RecipeSnippetGenerator.Type.values()) {
                if (!recipeType.isAvailable()) continue;
                String groupKey = typeGroupKey(recipeType);
                if (!matchesTypeSearch(recipeType, query)) continue;
                grouped.computeIfAbsent(groupKey, ignored -> new ArrayList<>()).add(recipeType);
            }
        }

        List<TypeGroupLayout> layouts = new ArrayList<>();
        int offset = 0;
        for (Map.Entry<String, List<RecipeSnippetGenerator.Type>> entry : grouped.entrySet()) {
            int headerOffset = offset;
            offset += TYPE_GROUP_HEADER_HEIGHT;
            List<TypeCardRow> rows = new ArrayList<>();
            List<RecipeSnippetGenerator.Type> types = entry.getValue();
            if (!collapsedTypeGroups.contains(entry.getKey())) {
                for (int index = 0; index < types.size(); index += 2) {
                    RecipeSnippetGenerator.Type second = index + 1 < types.size() ? types.get(index + 1) : null;
                    rows.add(new TypeCardRow(offset, types.get(index), second));
                    offset += TYPE_CARD_HEIGHT + TYPE_CARD_GAP;
                }
            }
            layouts.add(new TypeGroupLayout(entry.getKey(), headerOffset, List.copyOf(rows), offset, List.copyOf(types)));
        }
        return layouts;
    }

    static List<RecipeSnippetGenerator.Type> typeListTypes() {
        return typeListTypes(typeGroupLayouts());
    }

    private static List<RecipeSnippetGenerator.Type> typeListTypes(List<TypeGroupLayout> groups) {
        Set<RecipeSnippetGenerator.Type> types = new LinkedHashSet<>();
        for (TypeGroupLayout group : groups) {
            for (TypeCardRow row : group.rows()) {
                types.add(row.first());
                if (row.second() != null) types.add(row.second());
            }
        }
        return List.copyOf(types);
    }

    static void moveTypeCursorTo(RecipeSnippetGenerator.Type recipeType) {
        int index = typeListTypes().indexOf(recipeType);
        if (index >= 0) typeCursorIndex = index;
    }

    private static void ensureTypeCursorVisible() {
        List<RecipeSnippetGenerator.Type> types = typeListTypes();
        if (types.isEmpty()) {
            typeCursorIndex = 0;
            return;
        }
        typeCursorIndex = Mth.clamp(typeCursorIndex, 0, types.size() - 1);
        RecipeSnippetGenerator.Type selected = types.get(typeCursorIndex);
        int listTop = top + TYPE_LIST_TOP;
        int listBottom = top + panelHeight - TYPE_LIST_BOTTOM_MARGIN;
        for (TypeGroupLayout group : typeGroupLayouts()) {
            for (TypeCardRow row : group.rows()) {
                if (row.first() != selected && row.second() != selected) continue;
                int cardY = listTop + row.topOffset() - typeScroll;
                if (cardY < listTop) typeScroll = row.topOffset();
                else if (cardY + TYPE_CARD_HEIGHT > listBottom) {
                    typeScroll = row.topOffset() + TYPE_CARD_HEIGHT - typeListViewportHeight();
                }
                typeScroll = Mth.clamp(typeScroll, 0, maxTypeScroll());
                return;
            }
        }
    }

    private static boolean handleTypeSelectKey(int key) {
        List<RecipeSnippetGenerator.Type> types = typeListTypes();
        if (types.isEmpty()) return false;
        typeCursorIndex = Mth.clamp(typeCursorIndex, 0, types.size() - 1);
        int pageStep = Math.max(2, (typeListViewportHeight() / (TYPE_CARD_HEIGHT + TYPE_CARD_GAP)) * 2);
        switch (key) {
            case GLFW.GLFW_KEY_UP -> typeCursorIndex = Math.max(0, typeCursorIndex - 2);
            case GLFW.GLFW_KEY_DOWN -> typeCursorIndex = Math.min(types.size() - 1, typeCursorIndex + 2);
            case GLFW.GLFW_KEY_LEFT -> typeCursorIndex = Math.max(0, typeCursorIndex - 1);
            case GLFW.GLFW_KEY_RIGHT -> typeCursorIndex = Math.min(types.size() - 1, typeCursorIndex + 1);
            case GLFW.GLFW_KEY_PAGE_UP -> typeCursorIndex = Math.max(0, typeCursorIndex - pageStep);
            case GLFW.GLFW_KEY_PAGE_DOWN -> typeCursorIndex = Math.min(types.size() - 1, typeCursorIndex + pageStep);
            case GLFW.GLFW_KEY_HOME -> typeCursorIndex = 0;
            case GLFW.GLFW_KEY_END -> typeCursorIndex = types.size() - 1;
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                typeKeyboardNavigation = false;
                selectRecipeType(types.get(typeCursorIndex));
                return true;
            }
            case GLFW.GLFW_KEY_SPACE -> {
                RecipeSnippetGenerator.Type selected = types.get(typeCursorIndex);
                toggleFavoriteRecipeType(selected);
                int nextIndex = typeListTypes().indexOf(selected);
                typeCursorIndex = nextIndex >= 0 ? nextIndex
                        : Mth.clamp(typeCursorIndex, 0, Math.max(0, typeListTypes().size() - 1));
                typeKeyboardNavigation = true;
                ensureTypeCursorVisible();
                return true;
            }
            default -> { return false; }
        }
        typeKeyboardNavigation = true;
        ensureTypeCursorVisible();
        return true;
    }

    private static boolean matchesTypeSearch(RecipeSnippetGenerator.Type recipeType, String query) {
        if (query.isEmpty()) return true;
        String groupKey = typeGroupKey(recipeType);
        return recipeType.label().toLowerCase(Locale.ROOT).contains(query)
                || recipeType.name().toLowerCase(Locale.ROOT).contains(query)
                || groupKey.contains(query)
                || typeGroupTitle(groupKey).toLowerCase(Locale.ROOT).contains(query);
    }

    private static void loadRecipeTypeViewPreferences() {
        if (typeViewPreferencesLoaded) return;
        RecipeTypeViewConfig.State preferences = RecipeTypeViewConfig.load(
                Minecraft.getInstance().gameDirectory.toPath());
        favoritesOnly = preferences.favoritesOnly();
        collapsedTypeGroups.clear();
        collapsedTypeGroups.addAll(preferences.collapsedGroups());
        recentRecipeTypes.clear();
        for (String typeName : preferences.recentTypes()) {
            try {
                RecipeSnippetGenerator.Type recentType = RecipeSnippetGenerator.Type.valueOf(typeName);
                if (recentType != RecipeSnippetGenerator.Type.REMOVE
                        && recentType != RecipeSnippetGenerator.Type.EXISTING
                        && recentType.isAvailable() && !recentRecipeTypes.contains(recentType)) {
                    recentRecipeTypes.add(recentType);
                }
            } catch (IllegalArgumentException ignored) {
                // Ignore recipe types removed by an update or an absent optional mod.
            }
        }
        typeViewPreferencesLoaded = true;
    }

    private static void rememberRecentRecipeType(RecipeSnippetGenerator.Type recipeType) {
        if (recipeType == RecipeSnippetGenerator.Type.REMOVE
                || recipeType == RecipeSnippetGenerator.Type.EXISTING) return;
        recentRecipeTypes.remove(recipeType);
        recentRecipeTypes.add(0, recipeType);
        if (recentRecipeTypes.size() > MAX_RECENT_RECIPE_TYPES) {
            recentRecipeTypes.subList(MAX_RECENT_RECIPE_TYPES, recentRecipeTypes.size()).clear();
        }
        RecipeTypeViewConfig.saveRecentTypes(Minecraft.getInstance().gameDirectory.toPath(),
                recentRecipeTypes.stream().map(Enum::name).toList());
        collapsedTypeGroups.remove("recent");
        typeScroll = 0;
    }

    private static Path favoriteTypesFile() {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve("config").resolve("kubejs_hand_copy_favorites.txt");
    }

    private static void loadFavoriteRecipeTypes() {
        if (favoritesLoaded) return;
        favoritesLoaded = true;
        Path file = favoriteTypesFile();
        if (Files.notExists(file)) return;
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                try {
                    favoriteRecipeTypes.add(RecipeSnippetGenerator.Type.valueOf(line.trim()));
                } catch (IllegalArgumentException ignored) {
                    // Ignore entries from newer or removed recipe types.
                }
            }
        } catch (IOException exception) {
            status =PlayerText.tr("读取配方类型收藏失败：%s", exception.getMessage());
        }
    }

    static void toggleFavoriteRecipeType(RecipeSnippetGenerator.Type recipeType) {
        if (!favoriteRecipeTypes.remove(recipeType)) {
            favoriteRecipeTypes.add(recipeType);
        }
        collapsedTypeGroups.remove("favorites");
        typeScroll = 0;
        try {
            Path file = favoriteTypesFile();
            Files.createDirectories(file.getParent());
            Files.write(file, favoriteRecipeTypes.stream().map(Enum::name).toList(), StandardCharsets.UTF_8);
            status =favoriteRecipeTypes.contains(recipeType) ? PlayerText.tr("已收藏“%s”。", recipeType.label()) : PlayerText.tr("已取消收藏“%s”。", recipeType.label());
        } catch (IOException exception) {
            status =PlayerText.tr("保存配方类型收藏失败：%s", exception.getMessage());
        }
    }

    static String typeGroupKey(RecipeSnippetGenerator.Type type) {
        if (AdditionalRecipeCompatibility.supports(type)) return switch (AdditionalRecipeCompatibility.modId(type)) {
            case "ae2" -> "applied"; case "eidolon_repraised" -> "eidolon"; default -> AdditionalRecipeCompatibility.modId(type);
        };
        if (DieselRecipeCompatibility.supports(type)) return "createdieselgenerators";
        if (MiAddRecipeCompatibility.supports(type)) return "mi_add";
        if (type.name().startsWith("CREATE_")) return "create";
        if (type.name().startsWith("MEK_")) return "mekanism";
        if (RecipeSnippetGenerator.isPneumaticCraft(type)) return "pneumaticcraft";
        if (RecipeSnippetGenerator.isModernIndustrialization(type)) return "modern_industrialization";
        if (type.name().startsWith("APPLIED_")) return "applied";
        if (type.name().startsWith("LYCHEE_")) return "lychee";
        if (type.name().startsWith("EIDOLON_")) return "eidolon";
        if (RecipeSnippetGenerator.isImmersiveEngineering(type)) return "immersiveengineering";
        if (type == RecipeSnippetGenerator.Type.REMOVE || type == RecipeSnippetGenerator.Type.EXISTING) return "system";
        return "minecraft";
    }

    static String typeGroupTitle(String key) {
        String fallback = switch (key) {
            case "favorites" -> "Favorites";
            case "recent" -> "Recently Used";
            case "mi_add" -> "mi add multiblocks (MMCR)";
            case "create" -> "Create";
            case "createdieselgenerators" -> "Create: Diesel Generators";
            case "mekanism" -> "Mekanism";
            case "modern_industrialization" -> "Modern Industrialization";
            case "extended_industrialization" -> "Extended Industrialization";
            case "industrialization_overdrive" -> "Industrialization Overdrive";
            case "applied" -> "Applied Energistics 2";
            case "lychee" -> "Lychee";
            case "eidolon" -> "Eidolon Repraised";
            case "immersiveengineering" -> "Immersive Engineering";
            case "pneumaticcraft" -> "PneumaticCraft";
            case "ltxi" -> "LTX Industries";
            case "ae2cs" -> "AE2 Crystal Science";
            case "botania" -> "Botania Revived";
            case "system" -> "System tools";
            default -> "Minecraft";
        };
        return Component.translatableWithFallback("screen.kubejs_hand_copy.group." + key, fallback).getString();
    }

    static int typeListViewportHeight() {
        return Math.max(0, panelHeight - TYPE_LIST_TOP - TYPE_LIST_BOTTOM_MARGIN);
    }

    private static int typeListContentHeight() {
        List<TypeGroupLayout> groups = typeGroupLayouts();
        return groups.isEmpty() ? 0 : groups.getLast().bottomOffset();
    }

    static int maxTypeScroll() {
        return Math.max(0, typeListContentHeight() - typeListViewportHeight());
    }

    static int typeCardWidth() {
        return Math.max(80, (formWidth() - 52) / 2);
    }

    private static void drawTypeScrollbar(GuiGraphics graphics, int listTop, int listBottom,
                                          int x, int maxScroll) {
        int trackHeight = Math.max(TYPE_SCROLLBAR_HANDLE_HEIGHT, listBottom - listTop);
        int availableTravel = trackHeight - TYPE_SCROLLBAR_HANDLE_HEIGHT;
        int handleY = listTop;
        if (maxScroll > 0) {
            handleY += Math.round(availableTravel * (typeScroll / (float) maxScroll));
        }
        LdlibUiStyle.drawSmallScroller(graphics, x, handleY, maxScroll > 0);
    }

    private static boolean handleTypeScrollbarClick(double mouseX, double mouseY) {
        int listTop = top + TYPE_LIST_TOP;
        int listBottom = top + panelHeight - TYPE_LIST_BOTTOM_MARGIN;
        int maxScroll = maxTypeScroll();
        if (maxScroll <= 0) return false;
        int x = left + formWidth() - 21;
        int trackHeight = Math.max(TYPE_SCROLLBAR_HANDLE_HEIGHT, listBottom - listTop);
        if (!inside(mouseX, mouseY, x - 3, listTop, TYPE_SCROLLBAR_HIT_WIDTH, trackHeight)) return false;

        int handleY = listTop + Math.round((trackHeight - TYPE_SCROLLBAR_HANDLE_HEIGHT)
                * (typeScroll / (float) maxScroll));
        if (mouseY >= handleY && mouseY < handleY + TYPE_SCROLLBAR_HANDLE_HEIGHT) {
            typeScrollbarDragging = true;
            typeScrollbarDragOffset = (int) mouseY - handleY;
        } else {
            int pageStep = Math.max(36, typeListViewportHeight() - TYPE_SCROLLBAR_HANDLE_HEIGHT);
            typeScroll = Mth.clamp(typeScroll + (mouseY < handleY ? -pageStep : pageStep), 0, maxScroll);
        }
        return true;
    }

    static void moveTypeScrollbar(double mouseY) {
        int listTop = top + TYPE_LIST_TOP;
        int listBottom = top + panelHeight - TYPE_LIST_BOTTOM_MARGIN;
        int maxScroll = maxTypeScroll();
        int trackHeight = Math.max(TYPE_SCROLLBAR_HANDLE_HEIGHT, listBottom - listTop);
        int availableTravel = trackHeight - TYPE_SCROLLBAR_HANDLE_HEIGHT;
        if (maxScroll <= 0 || availableTravel <= 0) {
            typeScroll = 0;
            return;
        }
        double handleOffset = Mth.clamp(mouseY - typeScrollbarDragOffset - listTop, 0, availableTravel);
        typeScroll = Mth.clamp((int) Math.round(handleOffset / availableTravel * maxScroll), 0, maxScroll);
    }

    private static boolean isPickingEditorIngredient() {
        return page == Page.EDIT && (pickingOutput >= 0 || pickingInput >= 0 || hasMultiSlotSelection()
                || pickingAssemblyStep >= 0 || pickingLycheePredicate >= 0);
    }

    private static boolean tryFillPickedSlotFromHoveredIngredient() {
        if (!isPickingEditorIngredient()) return false;
        Optional<HoveredIngredient> hovered = IngredientResolver.underMouse(Minecraft.getInstance());
        if (pickingLycheePredicate >= 0) {
            Optional<ItemStack> selectedBlockItem = hovered
                    .filter(ingredient -> !ingredient.isFluid() && !ingredient.itemStack().isEmpty()
                            && ingredient.itemStack().getItem() instanceof BlockItem)
                    .map(HoveredIngredient::itemStack);
            if (selectedBlockItem.isPresent()) {
                BlockItem blockItem = (BlockItem) selectedBlockItem.get().getItem();
                var blockId = BuiltInRegistries.BLOCK.getKey(blockItem.getBlock());
                if (blockId != null) {
                    lycheeFields[pickingLycheePredicate] = blockId.toString();
                    markEditorDraftDirty();
                    status = Component.translatable(
                            "screen.kubejs_hand_copy.lychee.status.block_selected", blockId).getString();
                    pickingLycheePredicate = -1;
                    return true;
                }
            }
            if (hovered.isPresent()) {
                status = Component.translatable(
                        "screen.kubejs_hand_copy.lychee.status.block_required").getString();
                return true;
            }
            return false;
        }
        if (hovered.isEmpty()) return false;
        HoveredIngredient ingredient = hovered.get();
        boolean output = pickingOutput >= 0;
        int index = output ? pickingOutput : pickingInput;
        boolean sequenceIngredient = pickingAssemblyStep >= 0;
        boolean fluidSlot = sequenceIngredient
                ? assemblySteps.get(pickingAssemblyStep).operation().fluidRequired()
                : isFluidSlot(output, index);
        Optional<ItemStack> item = ingredient.isFluid() || ingredient.itemStack().isEmpty()
                ? Optional.empty() : Optional.of(ingredient.itemStack());
        Optional<FluidStack> fluid = ingredient.isFluid()
                ? Optional.of(ingredient.fluidStack()) : Optional.empty();
        if (Screen.hasControlDown() && item.isPresent() && canPickInputTag()) {
            return openInputTagPicker(item.get());
        }
        if (hasMultiSlotSelection()) return applyMultiSlotIngredient(item, fluid);
        if (fluidSlot && fluid.isPresent()) {
            FluidStack selected = fluid.get().copy();
            if (selected.getAmount() <= 1) selected.setAmount(1000);
            HoveredIngredient value = HoveredIngredient.fluid(selected);
            if (output) {
                outputs[index] = value;
                outputChances[index] = 1.0;
            } else if (sequenceIngredient) assemblySteps.get(pickingAssemblyStep).ingredient(value);
            else {
                inputs[index] = value;
                if (isMIMachineType() || LtxRecipeCompatibility.supports(type)) miInputChances[index] = 1.0;
                if (RecipeSnippetGenerator.ieInputChance(type, index)) outputChances[index] = 1.0;
            }
            status =PlayerText.tr("已选择 %s：%s mB；滚轮调整数量。", BuiltInRegistries.FLUID.getKey(selected.getFluid()), selected.getAmount());
            markEditorDraftDirty();
        } else if (!fluidSlot && item.isPresent()) {
            ItemStack chosen = item.get().copy();
            if (!output) chosen.setCount(1);
            if (output) {
                outputs[index] = HoveredIngredient.item(chosen);
                outputChances[index] = 1.0;
                status =PlayerText.tr("输出已选择；滚轮调整数量。");
                markEditorDraftDirty();
            } else {
                HoveredIngredient value = HoveredIngredient.item(chosen);
                if (sequenceIngredient) {
                    assemblySteps.get(pickingAssemblyStep).ingredient(value);
                    status =PlayerText.tr("组装步骤物品已选择。");
                    markEditorDraftDirty();
                } else {
                    inputs[index] = value;
                    if (isMIMachineType() || LtxRecipeCompatibility.supports(type)) miInputChances[index] = 1.0;
                    if (RecipeSnippetGenerator.ieInputChance(type, index)) outputChances[index] = 1.0;
                    status =supportsSizedItemInput() ? PlayerText.tr("输入已选择；滚轮可调整所需数量。") : PlayerText.tr("输入已选择（保留物品组件）。");
                    markEditorDraftDirty();
                }
            }
        } else {
            status =fluidSlot ? PlayerText.tr("这个槽位需要流体，请在 JEI 中选择流体。") : PlayerText.tr("这个槽位需要物品，请在 JEI 中选择物品。");
            return true;
        }
        pickingOutput = -1;
        pickingInput = -1;
        pickingAssemblyStep = -1;
        pickingLycheePredicate = -1;
        return true;
    }

    private static boolean isJeiRecipeScreen(Screen screen) {
        var jei = JeiCopyPlugin.runtime();
        if (screen == null || jei == null) return false;
        Object recipeGui = jei.getRecipesGui();
        if (screen == recipeGui) return jei.getRecipesGui().getParentScreen().orElse(null) == owner;
        if (screen == owner) {
            try {
                Object open = recipeGui.getClass().getMethod("isOpen").invoke(recipeGui);
                return Boolean.TRUE.equals(open) && jei.getRecipesGui().getParentScreen().orElse(null) == owner;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return false;
            }
        }
        return jei.getRecipesGui().getParentScreen().orElse(null) == owner;
    }

    private static void handleJeiRecipeSelection(Screen screen, List<ResourceLocation> recipeIds) {
        if (jeiRecipeSelectionAction == JeiRecipeSelectionAction.REMOVE) {
            int staged = stageJeiRemoval(recipeIds);
            jeiRecipeSelectionAction = JeiRecipeSelectionAction.NONE;
            jeiSelectionScreenSeen = false;
            oldRecipeSelectionPrompt = "";
            status =staged == 0 ? PlayerText.tr("这些配方已经在暂存区。") : PlayerText.tr("已从 JEI 选择并暂存 %s 条配方删除语句。", staged);
            closeJeiRecipeScreen(screen);
            return;
        }
        if (jeiRecipeSelectionAction == JeiRecipeSelectionAction.SCRIPT_BLOCK_DELETE) {
            RecipeScriptInsertPanel.JeiDeleteResult result = scriptInsertPanel.deleteRecipeBlocksByIds(recipeIds);
            int staged = result.unmatchedIds().isEmpty() ? 0 : stageJeiRemoval(result.unmatchedIds());
            jeiRecipeSelectionAction = JeiRecipeSelectionAction.NONE;
            jeiSelectionScreenSeen = false;
            oldRecipeSelectionPrompt = "";
            status =result.deletedBlocks() > 0 ? PlayerText.tr("已从当前 JS 脚本删除 %s 个配方代码块%s。", result.deletedBlocks(), (staged > 0 ? PlayerText.tr("，另有 %s 条 event.remove 已加入暂存", staged) : "")) : staged > 0 ? PlayerText.tr("当前脚本没有对应代码块；已将 %s 条 event.remove 加入暂存区。", staged) : result.alreadyRemovedIds() > 0 ? PlayerText.tr("当前 JS 脚本已经包含这些配方的 event.remove。") : PlayerText.tr("当前 JS 脚本中没有匹配代码块。");
            closeJeiRecipeScreen(screen);
            return;
        }
        boolean alreadySelected = recipeIds.stream().allMatch(oldRecipeIdsToRemove::contains);
        if (alreadySelected) oldRecipeIdsToRemove.removeAll(recipeIds);
        else oldRecipeIdsToRemove.addAll(recipeIds);
        markEditorDraftDirty();
        selectingOldRecipe = true;
        jeiSelectionScreenSeen = true;
        oldRecipeSelectionPrompt = "可继续选择多条 · Esc 完成";
        status =PlayerText.tr("%s%s 个来源配方 ID；当前共 %s 个。按 Esc 返回编辑器。", (alreadySelected ? PlayerText.tr("已取消选择 ") : PlayerText.tr("已选择 ")), recipeIds.size(), oldRecipeIdsToRemove.size());
    }

    private static void closeJeiRecipeScreen(Screen screen) {
        if (screen != owner) {
            screen.onClose();
            return;
        }
        var jei = JeiCopyPlugin.runtime();
        if (jei != null) {
            try {
                jei.getRecipesGui().getClass().getMethod("onClose").invoke(jei.getRecipesGui());
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                Minecraft.getInstance().setScreen(owner);
            }
        }
    }

    public static void beginScriptBlockDeleteSelection() {
        if (!scriptInsertPanel.isOpen()) {
            status =PlayerText.tr("请先打开要管理的配方脚本。");
            return;
        }
        if (JeiCopyPlugin.runtime() == null) {
            status =PlayerText.tr("JEI 尚未就绪，暂时无法选择配方。");
            return;
        }
        selectingOldRecipe = false;
        jeiRecipeSelectionAction = JeiRecipeSelectionAction.SCRIPT_BLOCK_DELETE;
        jeiSelectionScreenSeen = false;
        oldRecipeSelectionPrompt = "按 R 打开配方 · 点选卡片 · Esc取消";
        status =PlayerText.tr("在右侧 JEI 物品上按 R 打开配方，再点击配方卡片；匹配代码块会从当前脚本删除。");
    }

    private static void startJeiRecipeSelection(JeiRecipeSelectionAction action) {
        if (JeiCopyPlugin.runtime() == null) {
            status =PlayerText.tr("JEI 尚未就绪，暂时无法选择配方。");
            return;
        }
        selectingOldRecipe = false;
        jeiRecipeSelectionAction = action;
        jeiSelectionScreenSeen = false;
        oldRecipeSelectionPrompt = "按 R 打开配方 · 点选卡片 · Esc取消";
        status =PlayerText.tr("已开始选择；在右侧 JEI 物品上按 R 打开配方，再点击要删除的配方卡片。");
    }

    private static int stageJeiRemoval(List<ResourceLocation> recipeIds) {
        int added = 0;
        for (ResourceLocation id : recipeIds) {
            String fragment = "event.remove({ id: '" + id + "' })";
            if (stagedRecipes.contains(fragment)) continue;
            stagedRecipes.add(fragment);
            stagedRecipeIds.add("");
            stagedRecipeTypes.add(RecipeSnippetGenerator.Type.REMOVE);
            stagedOriginalRecipeTypes.add("");
            stagedGraphDefinitions.add(new RecipeDependencyModel.Definition(
                    "kubejs_hand_copy:remove_" + stagedRecipes.size(), "remove", List.of(), List.of(), ""));
            stagedEditorDrafts.add(null);
            added++;
        }
        if (added > 0) {
            invalidateStageSearchResults();
            stagedCopyFilter = RecipeSnippetGenerator.Type.REMOVE;
            cachedStageLines = null;
            stageRemoveMode = false;
            stageScroll = Math.max(0, stagePreviewLines(Minecraft.getInstance().font).size() - stageVisibleLines());
            if (currentRecipePanel.isOpen()) currentRecipePanel.setStagedRecipes(recipeTreeStagedEntries());
            stageMessage =PlayerText.tr("已从 JEI 加入 %s 条删除配方语句", added);
            saveStagedState();
        }
        return added;
    }

    private static String failureMessage(Throwable failure) {
        Throwable cause = failure;
        while (cause.getCause() != null) cause = cause.getCause();
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }

    private static void openOldRecipeSelector() {
        ItemStack target = oldRecipeTargetStack();
        if (target.isEmpty()) {
            status =PlayerText.tr("请先选择一个物品产物；流体不能用于匹配物品配方。");
            return;
        }
        var jei = JeiCopyPlugin.runtime();
        if (jei == null) {
            status =PlayerText.tr("JEI 尚未就绪，暂时无法选择旧配方。");
            return;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(target.getItem());
        if (itemId == null) {
            status =PlayerText.tr("无法读取目标物品 ID。");
            return;
        }
        if (!itemId.toString().equals(oldRecipeTargetItemId)) oldRecipeIdsToRemove.clear();
        oldRecipeTargetItemId = itemId.toString();
        selectingOldRecipe = true;
        jeiSelectionScreenSeen = false;
        oldRecipeSelectionPrompt = "点选旧配方 · Esc";
        ItemStack focusStack = target.copyWithCount(1);
        IFocus<ItemStack> focus = jei.getJeiHelpers().getFocusFactory()
                .createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, focusStack);
        try {
            jei.getRecipesGui().show(focus);
            if (Minecraft.getInstance().screen == owner) {
                selectingOldRecipe = false;
                jeiSelectionScreenSeen = false;
                oldRecipeSelectionPrompt = "";
                status =PlayerText.tr("JEI 没有显示此物品的产物配方。");
            }
        } catch (RuntimeException exception) {
            selectingOldRecipe = false;
            jeiSelectionScreenSeen = false;
            oldRecipeSelectionPrompt = "";
            status =PlayerText.tr("无法打开 JEI 配方预览：%s", exception.getClass().getSimpleName());
        }
    }

    private static IRecipeLayoutDrawable<?> oldRecipeLayoutAt(Screen screen, double mouseX, double mouseY) {
        List<Object> targets = new ArrayList<>();
        if (screen != null) targets.add(screen);
        var jei = JeiCopyPlugin.runtime();
        if (jei != null && targets.stream().noneMatch(target -> target == jei.getRecipesGui())) {
            targets.add(jei.getRecipesGui());
        }
        for (Object target : targets) {
            try {
                var method = target.getClass().getMethod("getRecipeLayoutUnderMouse", double.class, double.class);
                if (!method.canAccess(target)) method.setAccessible(true);
                Object result = method.invoke(target, mouseX, mouseY);
                if (!(result instanceof Optional<?> optional) || optional.isEmpty()) continue;
                Object layoutWithButtons = optional.get();
                var layoutMethod = layoutWithButtons.getClass().getMethod("getRecipeLayout");
                if (!layoutMethod.canAccess(layoutWithButtons)) layoutMethod.setAccessible(true);
                Object drawable = layoutMethod.invoke(layoutWithButtons);
                if (drawable instanceof IRecipeLayoutDrawable<?> recipeLayout) return recipeLayout;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // Try the JEI runtime's recipe screen after checking the event screen.
            }
        }
        if (selectingOldRecipe || jeiRecipeSelectionAction != JeiRecipeSelectionAction.NONE) {
            oldRecipeSelectionPrompt = "JEI 卡片读取失败 · Esc 返回";
        }
        return null;
    }

    private static List<ResourceLocation> recipeSourceIds(IRecipeLayoutDrawable<?> layout) {
        LinkedHashSet<ResourceLocation> ids = new LinkedHashSet<>();
        try {
            // This accessor was added after JEI 19.57; keep older 1.21.1 packs usable.
            Object sources = IRecipeLayoutDrawable.class.getMethod("getSourceRecipeIds").invoke(layout);
            if (sources instanceof Iterable<?> values) {
                for (Object value : values) if (value instanceof ResourceLocation id) ids.add(id);
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Older JEI versions use the recipe/RecipeManager ID fallbacks below.
        }
        if (!ids.isEmpty()) return List.copyOf(ids);
        Object recipe = layout.getRecipe();
        if (recipe == null) return List.of();
        // JEI 19.64 and older wrap every vanilla/modded recipe in a RecipeHolder, which exposes id()
        // instead of getId()/getRegistryName(); this is the common path before JEI 19.57's source IDs.
        if (recipe instanceof RecipeHolder<?> holder) {
            ids.add(holder.id());
            return List.copyOf(ids);
        }
        for (String methodName : List.of("getId", "getRegistryName", "getRecipeId")) {
            try {
                java.lang.reflect.Method method = recipe.getClass().getMethod(methodName);
                if (!method.canAccess(recipe)) method.setAccessible(true);
                Object value = method.invoke(recipe);
                ResourceLocation id = value instanceof ResourceLocation resourceLocation
                        ? resourceLocation
                        : value instanceof String string ? ResourceLocation.tryParse(string) : null;
                if (id != null) {
                    ids.add(id);
                    break;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // JEI add-on recipes may not implement all common ID accessors.
            }
        }
        if (ids.isEmpty() && Minecraft.getInstance().level != null) {
            for (var holder : Minecraft.getInstance().level.getRecipeManager().getRecipes()) {
                if (holder.value() == recipe) {
                    ids.add(holder.id());
                    break;
                }
            }
        }
        return List.copyOf(ids);
    }

    private static void drawOldRecipeSelectionHint(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        String title = selectingOldRecipe ? PlayerText.tr("禁用旧配方")
                : jeiRecipeSelectionAction == JeiRecipeSelectionAction.SCRIPT_BLOCK_DELETE
                ? PlayerText.tr("删除脚本配方块") : PlayerText.tr("从 JEI 删除配方");
        String prompt = oldRecipeSelectionPrompt.startsWith("无来源") ? PlayerText.tr("无来源 ID · 换一个配方")
                : oldRecipeSelectionPrompt.startsWith("JEI 卡片读取失败") ? PlayerText.tr("读取失败 · 请重试")
                : selectingOldRecipe ? PlayerText.tr("可点选多张配方卡片 · Esc 完成") : PlayerText.tr("按 R 打开配方后点卡片 · Esc 返回");
        String selectedCount = selectingOldRecipe ? PlayerText.tr("已选 ") + oldRecipeIdsToRemove.size() : "JEI";
        int boxWidth = Math.min(190, Math.max(1, screenWidth(screen) - 16));
        int boxHeight = 32;
        int x = 8;
        int y = 8;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 6000);
        LdlibUiStyle.drawPanelBackground(graphics, x, y, boxWidth, boxHeight);
        int titleX = x + 7;
        int countX = x + boxWidth - font.width(selectedCount) - 7;
        graphics.drawString(font, title, titleX, y + 5, COLOR_ACCENT, false);
        graphics.drawString(font, selectedCount, countX, y + 5, COLOR_SECONDARY, false);
        graphics.fill(x + 5, y + 15, x + boxWidth - 5, y + 16, LdlibUiStyle.FRAME);
        graphics.drawString(font, clipped(font, prompt, boxWidth - 14), x + 7, y + 21,
                COLOR_TEXT, false);
        IRecipeLayoutDrawable<?> hovered = oldRecipeLayoutAt(screen, mouseX, mouseY);
        if (hovered != null) {
            var rect = hovered.getRectWithBorder();
            graphics.renderOutline(rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight(), COLOR_ACTIVE);
        }
        graphics.pose().popPose();
    }

    private static int formWidth() {
        return panelWidth - stageWidth();
    }

    private static int stageWidth() {
        return stageWidth;
    }

    /** Staging status label width. The label is inset 10px from each side of the column. */
    static int stageCountLabelWidth(int stageColumnWidth) {
        return Math.max(1, stageColumnWidth - 20);
    }

    /** Empty-staging hint width. The hint is drawn inset 16px from each side of the column. */
    static int stageEmptyHintWidth(int stageColumnWidth) {
        return Math.max(1, stageColumnWidth - 32);
    }

    /** Staged script preview width. The text is inset from the column and the scrollbar. */
    static int stageScriptPreviewWidth(int stageColumnWidth) {
        return Math.max(1, stageColumnWidth - 42);
    }

    private static void setStageColumnWidth(int width) {
        if (stageWidth != width) cachedStageLines = null;
        stageWidth = width;
    }

    private static int minimumPanelWidth() {
        return FORM_MIN_WIDTH + stageWidth();
    }

    private static int stageLeft() {
        return STAGE_ON_LEFT ? left : left + formWidth();
    }

    private static int editorLeft() {
        return STAGE_ON_LEFT ? left + stageWidth() : left;
    }

    private static int dividerX() {
        return STAGE_ON_LEFT ? editorLeft() : stageLeft();
    }

    private static boolean isStageX(double x) {
        return x >= stageLeft() && x < stageLeft() + stageWidth();
    }

    private static double editorMouseX(double x) {
        return x - (editorLeft() - left);
    }

    private static int headerCloseX() {
        return left + panelWidth - 8 - CLOSE_BUTTON_WIDTH;
    }

    private static boolean showMbd2Button() {
        return page == Page.TYPE_SELECT && !currentRecipePanel.isOpen() && !scriptInsertPanel.isOpen()
                && ModList.get().isLoaded("mbd2");
    }

    private static void openMbd2Editor() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.isLocalServer()) {
            stageMessage =PlayerText.tr("MBD2 编辑器仅支持单人世界");
            status = stageMessage;
            return;
        }
        if (minecraft.player == null || minecraft.player.connection.getCommands().getRoot()
                .getChild("mbd2_editor") == null) {
            stageMessage =PlayerText.tr("无法打开 MBD2：需要管理员权限或命令尚未就绪");
            status = stageMessage;
            return;
        }
        var connection = minecraft.player.connection;
        close();
        connection.sendCommand("mbd2_editor");
    }

    private static int headerClearButtonX() {
        return headerCloseX() - 6 - CLEAR_BUTTON_WIDTH;
    }

    private static int treeFullscreenButtonX() {
        return headerCloseX() - 6 - treeFullscreenButtonWidth();
    }

    private static int headerZoomAnchorX() {
        if (currentRecipePanel.isOpen()) return treeFullscreenButtonX();
        if (page == Page.EDIT && !scriptInsertPanel.isOpen()) return headerClearButtonX();
        return headerCloseX();
    }

    private static int headerZoomInX() {
        return headerZoomAnchorX() - 8 - ZOOM_BUTTON_WIDTH;
    }

    private static int headerZoomResetX() {
        return headerZoomInX() - 4 - ZOOM_RESET_WIDTH;
    }

    private static int headerZoomOutX() {
        return headerZoomResetX() - 4 - ZOOM_BUTTON_WIDTH;
    }

    private static int treeFullscreenButtonWidth() {
        return 90;
    }

    private static void toggleTreeCanvasFullscreen() {
        treeFullscreen = !treeFullscreen;
        currentRecipePanel.setFullscreen(treeFullscreen);
        if (owner != null) layout(owner);
    }

    private static float baselineScale(Screen screen) {
        return Math.min(1.0F, Math.min((float) Math.max(1, screenWidth(screen) / 2) / minimumPanelWidth(),
                (float) Math.max(1, screenHeight(screen)) / MIN_HEIGHT));
    }

    private static float maximumScale(Screen screen) {
        float maxWidth = Math.max(1.0F, screenWidth(screen) * 0.75F);
        return Math.max(0.1F, Math.min(2.0F, Math.min(maxWidth / minimumPanelWidth(),
                (float) Math.max(1, screenHeight(screen)) / minimumEditorHeight())));
    }

    private static float effectiveZoom() {
        return owner == null ? UiScaleConfig.zoom() : uiScale / baselineScale(owner);
    }

    private static void adjustUiSize(int direction) {
        if (owner == null) return;
        float current = effectiveZoom();
        if (direction > 0 && (UiScaleConfig.zoom() >= UiScaleConfig.MAX_ZOOM - 0.0001F
                || uiScale >= maximumScale(owner) - 0.0001F)) {
            stageMessage =PlayerText.tr("已达当前屏幕放大上限");
            return;
        }
        if (direction < 0 && current <= UiScaleConfig.MIN_ZOOM + 0.0001F) {
            stageMessage =PlayerText.tr("已达缩小下限");
            return;
        }
        int step = direction > 0 ? (int) Math.floor(current * 10 + 0.0001F) + 1
                : (int) Math.ceil(current * 10 - 0.0001F) - 1;
        UiScaleConfig.setZoom(step / 10.0F);
        layout(owner);
        stageMessage =PlayerText.tr("界面大小 %s%", Math.round(effectiveZoom() * 100));
    }

    private static void resetUiSize() {
        if (owner == null) return;
        UiScaleConfig.reset();
        layout(owner);
        stageMessage =PlayerText.tr("界面大小已恢复默认");
    }

    private static void layout(Screen screen) {
        int currentScreenWidth = screenWidth(screen);
        int currentScreenHeight = screenHeight(screen);
        int halfWidth = Math.max(1, currentScreenWidth / 2);
        int availableHeight = Math.max(1, currentScreenHeight);
        uiScale = Math.min(baselineScale(screen) * UiScaleConfig.zoom(), maximumScale(screen));
        int desiredWidth = treeFullscreen && currentRecipePanel.isOpen() ? Math.max(1, currentScreenWidth) : halfWidth;
        int minimumPanelWidth = minimumPanelWidth();
        int availableWidth = Math.max(desiredWidth, Math.round(minimumPanelWidth * uiScale));
        panelWidth = Math.max(minimumPanelWidth, Math.round(availableWidth / uiScale));
        panelHeight = Math.max(minimumEditorHeight(), Math.round(availableHeight / uiScale));
        left = 0;
        top = 0;
        typeScroll = Mth.clamp(typeScroll, 0, maxTypeScroll());
    }

    private static int screenWidth(Screen screen) {
        if (screen.width > 0) return screen.width;
        return Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledWidth());
    }

    private static int screenHeight(Screen screen) {
        if (screen.height > 0) return screen.height;
        return Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledHeight());
    }

    private static void drawSlot(GuiGraphics graphics, int x, int y, int width, int height, boolean active) {
        LdlibUiStyle.drawSlotBackground(graphics, x, y, width, height, active);
    }

    private static void drawGridFrame(GuiGraphics graphics, int x, int y, int size, int slotSize) {
        drawGridFrame(graphics, x, y, size, slotSize, gridStep());
    }

    private static void drawGridFrame(GuiGraphics graphics, int x, int y, int size, int slotSize, int step) {
        int extent = size * slotSize + (size - 1) * (step - slotSize);
        int frameSize = extent + 12;
        LdlibUiStyle.drawPanelBackground(graphics, x, y, frameSize, frameSize);
        int innerX = x + 6;
        int innerY = y + 6;

        for (int row = 0; row < size; row++) {
            for (int column = 0; column < size; column++) {
                int cellX = innerX + column * step;
                int cellY = innerY + row * step;
                drawSlot(graphics, cellX, cellY, slotSize, slotSize, false);
            }
        }
    }

    private static void drawButton(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                                   String text, int mouseX, int mouseY, boolean primary) {
        if (ldlibEditorDecorations) {
            WorkshopEditorPanel.recordButton(x, y, width, height, text, primary);
            return;
        }
        boolean hovered = inside(mouseX, mouseY, x, y, width, height);
        drawButtonBackground(graphics, x, y, width, height, hovered || primary);
        LdlibUiStyle.drawButtonText(graphics, font, text, x, y, width, height, hovered || primary, true);
    }

    private static void drawSeparator(GuiGraphics graphics, int x, int y, int width) {
        graphics.fill(x, y, x + width, y + 1, COLOR_SHADOW);
        graphics.fill(x, y + 1, x + width, y + 2, COLOR_GRID_LINE);
    }

    private static void drawPanelTexture(GuiGraphics graphics, int x, int y, int width, int height) {
        LdlibUiStyle.drawPanelBackground(graphics, x, y, width, height);
    }

    private static void drawButtonBackground(GuiGraphics graphics, int x, int y, int width, int height,
                                             boolean hovered) {
        LdlibUiStyle.drawButtonBackground(graphics, x, y, width, height, hovered);
    }

    private static void drawCentered(Font font, GuiGraphics graphics, String text, int x, int y,
                                     int width, int color) {
        graphics.drawString(font, text, x + Math.max(0, (width - font.width(text)) / 2), y, color, false);
    }

    private static void drawCenteredStringWithColor(GuiGraphics graphics, Font font, String text,
                                                     int centerX, int y, int color) {
        graphics.drawString(font, text, centerX - font.width(text) / 2, y, color, false);
    }

    private static String tr(String key, Object... args) {
        return Component.translatable("screen.kubejs_hand_copy." + key, args).getString();
    }

    /** Draw wrapped lines downward. A line that already fits stays a single line. */
    private static void drawWrappedPanelText(GuiGraphics graphics, Font font, String text,
                                             int x, int y, int width, int color) {
        int lineY = y;
        for (String line : WorkshopWidgets.wrapped(font, text == null ? "" : text, width)) {
            graphics.drawString(font, line, x, lineY, color, false);
            lineY += 11;
        }
    }

    private static String clipped(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private static void setFocusedValue(String value) {
        if (idFocused) {
            if (value.equals(recipeId)) return;
            recipeId = value;
            if (recipeIdBox != null && !recipeIdBox.isFocused()) recipeIdBox.setValue(value);
            markEditorDraftDirty();
        } else if (timeFocused) {
            cookingTime = value;
            markEditorDraftDirty();
        } else if (loopsFocused) {
            assemblyLoops = value;
            markEditorDraftDirty();
        } else if (matterCannonWeightFocused) {
            matterCannonWeight = value;
            markEditorDraftDirty();
        } else if (mekFieldFocused >= 0 && mekFieldFocused < mekFields.length) {
            mekFields[mekFieldFocused] = value;
            markEditorDraftDirty();
        } else if (lycheeFieldFocused >= 0 && lycheeFieldFocused < lycheeFields.length) {
            lycheeFields[lycheeFieldFocused] = value;
            markEditorDraftDirty();
        } else if (eidolonFieldFocused >= 0 && eidolonFieldFocused < eidolonFields.length) {
            eidolonFields[eidolonFieldFocused] = value;
            markEditorDraftDirty();
        } else if (ieFieldFocused >= 0 && ieFieldFocused < ieFields.length) {
            ieFields[ieFieldFocused] = value;
            markEditorDraftDirty();
        }
    }


    static String chromeText(String key, Object... args) {
        return tr(key, args);
    }

    static String chromeTitle() {
        if (currentRecipePanel.isOpen()) return tr("header.title.tree");
        if (scriptInsertPanel.isOpen()) return tr("header.title.insert");
        if (page == Page.TYPE_SELECT) return tr("header.title.types");
        return type != null ? type.label() : tr("title");
    }

    static String chromeBackLabel() {
        return currentRecipePanel.isOpen() || scriptInsertPanel.isOpen() ? tr("header.back") : tr("header.types");
    }

    static String chromeZoomLabel() {
        return Math.round(effectiveZoom() * 100) + "%";
    }

    static String chromeCloseShortcut() {
        return ClientKeyRegistration.OPEN_RECIPE_CREATOR.getTranslatedKeyMessage().getString();
    }

    static boolean chromeShowBack() {
        return currentRecipePanel.isOpen() || scriptInsertPanel.isOpen() || page != Page.TYPE_SELECT;
    }

    static boolean chromeShowMbd2() {
        return showMbd2Button();
    }

    static boolean chromeShowClear() {
        return page == Page.EDIT && !currentRecipePanel.isOpen() && !scriptInsertPanel.isOpen();
    }

    static boolean chromeShowFullscreen() {
        return currentRecipePanel.isOpen();
    }

    static int chromeTreeX() {
        return 12;
    }

    static int chromeBackX() {
        return 106;
    }

    static int chromeCloseX() {
        return headerCloseX() - left;
    }

    static int chromeClearX() {
        return headerClearButtonX() - left;
    }

    static int chromeFullscreenX() {
        return treeFullscreenButtonX() - left;
    }

    static int chromeFullscreenWidth() {
        return treeFullscreenButtonWidth();
    }

    static int chromeZoomOutX() {
        return headerZoomOutX() - left;
    }

    static int chromeZoomResetX() {
        return headerZoomResetX() - left;
    }

    static int chromeZoomInX() {
        return headerZoomInX() - left;
    }

    static int chromeTitleX() {
        boolean showBack = chromeShowBack();
        int titleX = STAGE_ON_LEFT ? editorLeft() + 10 : left + (showBack ? 190 : 106);
        return titleX - left;
    }

    static int chromeTitleWidth() {
        return Math.max(0, (headerZoomOutX() - 8) - (chromeTitleX() + left));
    }

    static void chromeOpenRecipeTree() {
        clearTypeSearchFocus();
        openRecipeTree();
    }

    static void chromeGoBack() {
        clearTypeSearchFocus();
        if (currentRecipePanel.isOpen()) {
            if (!currentRecipePanel.handleEscape()) currentRecipePanel.close();
        } else if (scriptInsertPanel.isOpen()) {
            scriptInsertPanel.close();
        } else {
            page = Page.TYPE_SELECT;
            typeScrollbarDragging = false;
            clearMultiSlotSelection();
            clearInputTagPicker();
            clearRecipeInputFocus();
            pickingInput = pickingOutput = pickingAssemblyStep = pickingLycheePredicate = -1;
            status = PlayerText.tr("返回类型列表；已填内容会保留。");
        }
    }

    static void chromeOpenMbd2() {
        openMbd2Editor();
    }

    static void chromeClear() {
        clearRecipeSelections();
        if (type == RecipeSnippetGenerator.Type.CREATE_SEQUENCED_ASSEMBLY) applyDefaultSequenceTransitionItem();
        pendingEditorDraft = null;
        pendingEditorDraftEditingIndex = -1;
        pendingEditorDraftBaseFragment = "";
        markEditorDraftDirty();
        saveStagedState();
        stageMessage = tr("editor.status.cleared_stage");
        status = tr("editor.status.cleared");
    }

    static void chromeToggleFullscreen() {
        clearTypeSearchFocus();
        toggleTreeCanvasFullscreen();
    }

    static void chromeZoomOut() {
        adjustUiSize(-1);
    }

    static void chromeZoomReset() {
        resetUiSize();
    }

    static void chromeZoomIn() {
        adjustUiSize(1);
    }

    static void chromeClose() {
        clearTypeSearchFocus();
        close();
    }

    static int uiLeft() { return left; }
    static int uiTop() { return top; }
    static int uiPanelWidth() { return panelWidth; }
    static int uiPanelHeight() { return panelHeight; }
    static int uiFormWidth() { return formWidth(); }
    static int uiEditorOffsetX() { return editorLeft() - left; }
    static int uiStageLeft() { return stageLeft() - left; }
    static int uiStageWidth() { return stageWidth(); }
    static float uiScale() { return uiScale; }
    static boolean uiTypeSelectOpen() {
        return page == Page.TYPE_SELECT && !currentRecipePanel.isOpen() && !scriptInsertPanel.isOpen();
    }
    static boolean uiEditorOpen() {
        return page == Page.EDIT && !currentRecipePanel.isOpen() && !scriptInsertPanel.isOpen();
    }
    static boolean uiTreeOpen() { return currentRecipePanel.isOpen() && !treeFullscreen; }
    static boolean uiTreeFullscreen() { return currentRecipePanel.isOpen() && treeFullscreen; }
    static boolean uiInsertOpen() { return scriptInsertPanel.isOpen(); }
    static boolean uiStagingVisible() { return true; }
    static int typeListAreaTop() { return TYPE_LIST_TOP; }
    static int typeListBottomMargin() { return TYPE_LIST_BOTTOM_MARGIN; }
    static int typeListCardHeight() { return TYPE_CARD_HEIGHT; }
    static int typeListGroupHeaderHeight() { return TYPE_GROUP_HEADER_HEIGHT; }
    static int typeListScrollbarWidth() { return TYPE_SCROLLBAR_WIDTH; }
    static int typeListScrollbarHitWidth() { return TYPE_SCROLLBAR_HIT_WIDTH; }
    static int typeListScrollbarHandleHeight() { return TYPE_SCROLLBAR_HANDLE_HEIGHT; }
    static int typeListScroll() { return typeScroll; }
    static void setTypeListScroll(int value) { typeScroll = Mth.clamp(value, 0, maxTypeScroll()); }
    static int typeListCursor() { return typeCursorIndex; }
    static boolean typeListKeyboardSelected() { return typeKeyboardNavigation; }
    static String typeSearchValue() { return typeSearch; }
    static void applyTypeSearch(String value) {
        if (!typeSearch.equals(value)) {
            typeScroll = 0;
            typeCursorIndex = 0;
            typeKeyboardNavigation = false;
            collapsedTypeGroups.clear();
        }
        typeSearch = value;
        if (typeSearchBox != null && !typeSearchBox.getValue().equals(value)) typeSearchBox.setValue(value);
    }
    static boolean typeListFavoritesOnly() { return favoritesOnly; }
    static boolean typeListFavorite(RecipeSnippetGenerator.Type recipeType) {
        return favoriteRecipeTypes.contains(recipeType);
    }
    static boolean typeListGroupCollapsed(String key) { return collapsedTypeGroups.contains(key); }
    static void typeListToggleFavorites() {
        favoritesOnly = !favoritesOnly;
        typeScroll = 0;
        typeCursorIndex = 0;
        typeKeyboardNavigation = false;
        collapsedTypeGroups.clear();
        RecipeTypeViewConfig.saveFavoritesOnly(Minecraft.getInstance().gameDirectory.toPath(), favoritesOnly);
        RecipeTypeViewConfig.saveCollapsedGroups(Minecraft.getInstance().gameDirectory.toPath(), collapsedTypeGroups);
        status = favoritesOnly ? PlayerText.tr("现在只显示已收藏的配方类型。") : PlayerText.tr("现在显示全部配方类型。");
    }
    static void typeListToggleGroup(String key) {
        if (!collapsedTypeGroups.remove(key)) collapsedTypeGroups.add(key);
        RecipeTypeViewConfig.saveCollapsedGroups(Minecraft.getInstance().gameDirectory.toPath(), collapsedTypeGroups);
        typeCursorIndex = 0;
        typeKeyboardNavigation = false;
        typeScroll = Mth.clamp(typeScroll, 0, maxTypeScroll());
        status = collapsedTypeGroups.contains(key)
                ? PlayerText.tr("已收起“%s”配方分类。", typeGroupTitle(key))
                : PlayerText.tr("已展开“%s”配方分类。", typeGroupTitle(key));
    }
    static void typeListClearSearch() {
        applyTypeSearch("");
        typeScroll = 0;
        clearTypeSearchFocus();
    }
    static void typeListSetSearchFocused(boolean focused) {
        typeSearchFocused = focused;
        if (typeSearchBox != null) typeSearchBox.setFocused(false);
    }
    static boolean typeListScrollbarDragging() { return typeScrollbarDragging; }
    static void typeListSetScrollbarDragging(boolean dragging) { typeScrollbarDragging = dragging; }
    static void typeListBeginScrollbarDrag(int offset) {
        typeScrollbarDragging = true;
        typeScrollbarDragOffset = offset;
    }
    static int typeListScrollbarDragOffset() { return typeScrollbarDragOffset; }
    static CurrentRecipePanel uiCurrentRecipePanel() { return currentRecipePanel; }
    static RecipeScriptInsertPanel uiScriptInsertPanel() { return scriptInsertPanel; }
    static void setUiStatus(String value) { status = value; }
    static String uiStatus() { return status; }
    static String uiToastText() {
        if (scriptReloadToastText.isEmpty() || System.currentTimeMillis() >= scriptReloadToastExpiresAt) return "";
        return scriptReloadToastText;
    }
    static boolean uiToastSuccess() { return scriptReloadToastSuccess; }

    static void stageToggleWrapper() {
        includeEventWrapper = !includeEventWrapper;
        cachedStageLines = null;
        stageMessage = includeEventWrapper ? PlayerText.tr("复制时包含事件外壳") : PlayerText.tr("复制时仅输出配方语句");
        stageScroll = 0;
        saveStagedState();
    }
    static void stageCycleFilter() { cycleStagedCopyFilter(1); }
    static void stageOpenFile() { openRecipeFile(); }
    static void stageOpenInsert() {
        stageRemoveMode = false;
        clearStageSearchFocus();
        clearRecipeInputFocus();
        pickingInput = pickingOutput = pickingAssemblyStep = pickingLycheePredicate = -1;
        currentRecipePanel.close();
        scriptInsertPanel.open();
    }
    static void stageReload() {
        stageRemoveMode = false;
        stageMessage = scriptInsertPanel.reloadScriptsAndRecipes();
    }
    static void stageCopyFiltered() { copyFilteredStagedRecipes(); }
    static void stageOrganize() { organizeStagedCode(); }
    static void stageUndo() { undoOrRestoreStagedRecipe(); }
    static void stageToggleManage() {
        if (stagedRecipes.isEmpty()) {
            stageMessage = PlayerText.tr("暂存区为空");
            stageRemoveMode = false;
            clearStageSearchFocus();
        } else {
            stageRemoveMode = !stageRemoveMode;
            stageRemoveScroll = 0;
            stageListCursor = 0;
            clearStageSearchFocus();
            stageMessage = stageRemoveMode
                    ? PlayerText.tr("Ctrl+F搜索 · ↑↓选择 · Alt+↑↓排序 · Enter复制 · R还原 · Shift+R新建副本 · Del删除 · Esc退出")
                    : PlayerText.tr("已退出单条管理");
        }
    }
    static void stageClearAll() {
        clickStage(stageActionX(2) + 1, top + panelHeight - 42 + 1);
    }
    static boolean stageRemoveMode() { return stageRemoveMode; }
    static boolean stageWrapperOn() { return includeEventWrapper; }
    static boolean stageOrganizeOn() { return organizeStageOutput; }
    static boolean stageHasDeleted() { return lastRemovedStageEntry != null; }
    static String stageCountText() { return tr("stage.count", stagedRecipes.size(), stageMessage); }
    static String stageWrapperLabel() { return includeEventWrapper ? tr("stage.wrapper_on") : tr("stage.wrapper_off"); }
    static String stageFilterLabel() {
        String filter = stagedCopyFilter == null ? tr("stage.filter_all") : clipped(Minecraft.getInstance().font, stagedCopyFilter.label(), stageWidth() - 78);
        return tr("stage.filter", filter);
    }
    static String stageCopyLabel() { return stagedCopyFilter == null ? tr("stage.copy_all") : tr("stage.copy_type"); }
    static String stageOrganizeLabel() { return organizeStageOutput ? tr("stage.organize_on") : tr("stage.organize"); }
    static String stageUndoLabel() { return lastRemovedStageEntry == null ? tr("stage.undo") : tr("stage.restore_deleted"); }
    static int stageActionXUi(int index) { return stageActionX(index) - stageLeft(); }
    static int stageFooterActionXUi(int index) { return stageFooterActionX(index) - stageLeft(); }
    static int stageActionW() { return stageActionWidth(); }
    static int stageFooterActionW() { return stageFooterActionWidth(); }
    static int stagePreviewTopUi() { return stagePreviewTop() - top; }
    static int stagePreviewBottomUi() { return stagePreviewBottom() - top; }
    static int stageListTopUi() { return stageListTop() - top; }
    static boolean stageInsertOpen() { return scriptInsertPanel.isOpen(); }
    static void paintStagePreview(net.minecraft.client.gui.GuiGraphics graphics, net.minecraft.client.gui.Font font) {
        int x = stageLeft();
        if (stageRemoveMode) drawStageRecipeList(graphics, font, x, stagePreviewTop(), stagePreviewBottom(), -10000, -10000);
        else drawStageCode(graphics, font, x, stagePreviewTop(), stagePreviewBottom());
    }
    static void clickStagePreview(double localX, double localY, int button) {
        if (button != 0) return;
        clickStage(stageLeft() + localX, top + localY);
    }
    static void applyStageSearch(String value) {
        if (value == null) value = "";
        if (!value.equals(stageSearchQuery)) {
            stageSearchQuery = value;
            stageRemoveScroll = 0;
            stageListCursor = 0;
            invalidateStageSearchResults();
        }
        if (stageSearchBox != null && !stageSearchBox.getValue().equals(value)) stageSearchBox.setValue(value);
    }
    static String stageSearchValue() { return stageSearchQuery; }
    static void stageScrollPreview(float deltaY) {
        if (deltaY == 0) return;
        if (stageRemoveMode) {
            int visibleRows = stageListVisibleRows();
            int maxScroll = Math.max(0, filteredStageIndices().size() - visibleRows);
            stageRemoveScroll = Mth.clamp(stageRemoveScroll + (deltaY < 0 ? 3 : -3), 0, maxScroll);
            keepStageListCursorVisible(filteredStageIndices().size(), visibleRows);
            return;
        }
        int maxScroll = Math.max(0, stagePreviewLines(Minecraft.getInstance().font).size() - stageVisibleLines());
        stageScroll = Mth.clamp(stageScroll + (deltaY < 0 ? 3 : -3), 0, maxScroll);
    }
    static void stageBeginDividerDrag(float windowX) {
        long now = Util.getMillis();
        if (lastStageDividerClickMillis != 0 && now - lastStageDividerClickMillis <= 300) {
            setStageColumnWidth(DEFAULT_STAGE_WIDTH);
            UiScaleConfig.setStageWidth(stageWidth);
            stageDividerDragging = false;
            lastStageDividerClickMillis = 0;
            if (owner != null) layout(owner);
            stageMessage = Component.translatable("screen.kubejs_hand_copy.stage.width_reset").getString();
            return;
        }
        lastStageDividerClickMillis = now;
        stageDividerDragging = true;
        stageDividerDragOffset = Math.round(windowX - dividerX());
    }
    static boolean stageDividerOnLeft() { return STAGE_ON_LEFT; }
    static void stageSetSearchFocused(boolean focused) {
        stageSearchFocused = focused;
        if (!focused && stageSearchBox != null) stageSearchBox.setFocused(false);
    }

    static void paintEditorDecorations(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        ldlibEditorDecorations = true;
        try {
            drawEditor(graphics, font, mouseX, mouseY);
        } finally {
            ldlibEditorDecorations = false;
        }
    }

    static void applyEditorRecipeId(String value) {
        recipeId = value == null ? "" : value;
        if (recipeIdBox != null && !recipeId.equals(recipeIdBox.getValue())) {
            recipeIdBox.setValue(recipeId);
        }
        markEditorDraftDirty();
    }

    static void focusEditorField(String key) {
        if ("recipe_id".equals(key)) {
            idFocused = true;
            return;
        }
        if ("cooking_time".equals(key)) timeFocused = true;
        else if ("assembly_loops".equals(key)) loopsFocused = true;
        else if ("matter_cannon_weight".equals(key)) matterCannonWeightFocused = true;
        else if (key != null && key.startsWith("mek:")) mekFieldFocused = Integer.parseInt(key.substring(4));
        else if (key != null && key.startsWith("lychee:")) lycheeFieldFocused = Integer.parseInt(key.substring(7));
        else if (key != null && key.startsWith("eidolon:")) eidolonFieldFocused = Integer.parseInt(key.substring(8));
        else if (key != null && key.startsWith("ie:")) ieFieldFocused = Integer.parseInt(key.substring(3));
    }

    static void clearLdlibEditorFieldFocus() {
        idFocused = timeFocused = loopsFocused = matterCannonWeightFocused = false;
        mekFieldFocused = lycheeFieldFocused = eidolonFieldFocused = ieFieldFocused = -1;
    }

    static void ldlibFieldFocusChanged(boolean focused) {
        ldlibFocusCount = Math.max(0, ldlibFocusCount + (focused ? 1 : -1));
    }

    static boolean ldlibTextFocused() {
        return ldlibFocusCount > 0;
    }

    static void resetLdlibFocus() {
        ldlibFocusCount = 0;
    }

    static int uiEditorMouseX() {
        return scaledMouseX - (editorLeft() - left);
    }

    static int uiEditorMouseY() {
        return scaledMouseY;
    }

    static int uiScreenMouseX() { return screenMouseX; }
    static int uiScreenMouseY() { return screenMouseY; }
    static int uiScreenWidth(Screen screen) { return screenWidth(screen); }
    static int uiScreenHeight(Screen screen) { return screenHeight(screen); }

    static void paintInsertDecorations(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        scriptInsertPanel.paintDecorations(graphics, font, left, top, formWidth(), panelHeight,
                mouseX, mouseY, filteredStagedRecipes().size(), includeEventWrapper);
    }

    static void clickInsertCanvas(double mouseX, double mouseY, int button) {
        scriptInsertPanel.mouseClicked(mouseX, mouseY, button, filteredStagedRecipes(), includeEventWrapper);
    }

    static void scrollInsertCanvas(double mouseX, double mouseY, double deltaY) {
        scriptInsertPanel.mouseScrolled(mouseX, mouseY, deltaY);
    }

    static void paintTreeDecorations(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        currentRecipePanel.setStagedRecipes(recipeTreeStagedEntries());
        currentRecipePanel.paintDecorations(graphics, font, left, top, formWidth(), panelHeight, mouseX, mouseY);
    }

    static void paintTreeFullscreen(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        currentRecipePanel.setStagedRecipes(recipeTreeStagedEntries());
        Screen screen = owner != null ? owner : Minecraft.getInstance().screen;
        int width = screen == null ? 1 : screenWidth(screen);
        int height = screen == null ? 1 : screenHeight(screen);
        currentRecipePanel.paintDecorations(graphics, font, 0, 0, width, height, mouseX, mouseY);
    }

    static boolean clickTreeCanvas(double mouseX, double mouseY, int button) {
        currentRecipePanel.mouseClicked(mouseX, mouseY, button, RecipeCreatorOverlay::stageLoadedRecipe);
        return true;
    }

    static void scrollTreeCanvas(double mouseX, double mouseY, double deltaY) {
        currentRecipePanel.mouseScrolled(mouseX, mouseY, deltaY);
    }

    static boolean uiChoosingSequenceDefault() { return choosingSequenceDefaultItem; }
    static boolean uiRegisteringSequenceItem() { return registeringSequenceItem; }

    static void cancelSequenceDefaultPicker() {
        choosingSequenceDefaultItem = false;
        status = PlayerText.tr("已取消选择过渡物品。");
    }

    static void pickSequenceDefaultItem(int index, int button) {
        clickSequenceDefaultPicker(sequenceDefaultPickerX() + 10 + 130, sequenceDefaultPickerY() + 28 + index * 26 + 11, button == 1 ? 1 : 0);
    }

    static void cancelSequenceItemRegistration() {
        registeringSequenceItem = false;
        clearSequenceItemRegistrationFocus();
        status = PlayerText.tr("已取消注册过渡物品。");
    }

    static void confirmSequenceItemRegistration() {
        clickSequenceItemRegistration(sequenceItemRegistrationX() + 79, sequenceItemRegistrationY() + 123, 0);
    }

    static void applySequenceItemId(String value) {
        ensureSequenceItemRegistrationBoxes(Minecraft.getInstance().font);
        if (!sequenceItemIdBox.getValue().equals(value)) sequenceItemIdBox.setValue(value == null ? "" : value);
    }

    static void applySequenceItemName(String value) {
        ensureSequenceItemRegistrationBoxes(Minecraft.getInstance().font);
        if (!sequenceItemNameBox.getValue().equals(value)) sequenceItemNameBox.setValue(value == null ? "" : value);
    }

    static String sequenceItemIdValue() {
        ensureSequenceItemRegistrationBoxes(Minecraft.getInstance().font);
        return sequenceItemIdBox.getValue();
    }

    static String sequenceItemNameValue() {
        ensureSequenceItemRegistrationBoxes(Minecraft.getInstance().font);
        return sequenceItemNameBox.getValue();
    }

    static void focusSequenceItemField(boolean id) {
        ensureSequenceItemRegistrationBoxes(Minecraft.getInstance().font);
        sequenceItemIdBox.setFocused(id);
        sequenceItemNameBox.setFocused(!id);
    }

    static void blurSequenceItemFields() {
        clearSequenceItemRegistrationFocus();
    }

    static void cancelInputTagPicker() {
        clearInputTagPicker();
        status = PlayerText.tr("已取消物品标签选择。");
    }

    static List<ResourceLocation> inputTagOptions() { return inputTagOptions; }
    static int inputTagScroll() { return inputTagScroll; }

    static void inputTagPrevPage() {
        if (!inputTagPageButtonVisible(false)) return;
        inputTagScroll = Math.max(0, inputTagScroll - inputTagVisibleRows());
    }

    static void inputTagNextPage() {
        if (!inputTagPageButtonVisible(true)) return;
        int rows = inputTagVisibleRows();
        inputTagScroll = Math.min(inputTagOptions.size() - rows, inputTagScroll + rows);
    }

    static String jeiHintTitle() {
        return selectingOldRecipe ? PlayerText.tr("禁用旧配方")
                : jeiRecipeSelectionAction == JeiRecipeSelectionAction.SCRIPT_BLOCK_DELETE
                ? PlayerText.tr("删除脚本配方块") : PlayerText.tr("从 JEI 删除配方");
    }

    static String jeiHintPrompt() {
        return oldRecipeSelectionPrompt.startsWith("无来源") ? PlayerText.tr("无来源 ID · 换一个配方")
                : oldRecipeSelectionPrompt.startsWith("JEI 卡片读取失败") ? PlayerText.tr("读取失败 · 请重试")
                : selectingOldRecipe ? PlayerText.tr("可点选多张配方卡片 · Esc 完成") : PlayerText.tr("按 R 打开配方后点卡片 · Esc 返回");
    }

    static String jeiHintCount() {
        return selectingOldRecipe ? PlayerText.tr("已选 ") + oldRecipeIdsToRemove.size() : "JEI";
    }

    static void paintJeiHintOutline(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        IRecipeLayoutDrawable<?> hovered = oldRecipeLayoutAt(screen, mouseX, mouseY);
        if (hovered != null) {
            var rect = hovered.getRectWithBorder();
            graphics.renderOutline(rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight(), COLOR_ACTIVE);
        }
    }
}


