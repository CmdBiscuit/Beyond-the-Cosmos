package com.beyondthecosmos.client.workbench;

import com.beyondthecosmos.workbench.Workbench;
import com.beyondthecosmos.workbench.WorkbenchContent;
import com.beyondthecosmos.workbench.WorkbenchRecipe;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.network.PacketDistributor;

public final class WorkbenchScreen extends Screen {
    private static final int WIDTH = 316, HEIGHT = 198, CELL = 20, COLUMNS = 6, ROWS = 8, ROW = 18;
    private static final int TABS_X = 6, GRID_X = 30, LIST_Y = 20, DETAILS_X = 158, DETAILS_WIDTH = WIDTH - DETAILS_X - 6;
    private static final int PANEL = 0xF0262A2F, FRAME = 0xFF59616B, INSET = 0xFF16191C, CELL_BACK = 0xFF30353B, HOVER = 0xFF444B54,
            PICKED = 0xFF2C5E8C, ACCENT = 0xFF5B9BD8, TEXT = 0xFFE8EAED, DIM = 0xFF98A1AB, ENOUGH = 0xFF7CD67C, SHORT = 0xFFE87272,
            CANNOT = 0x90181B1F;

    private final BlockPos bench;
    private WorkbenchRecipe.Tab tab = WorkbenchRecipe.Tab.ENGINES;
    private List<RecipeHolder<WorkbenchRecipe>> all = List.of(), shown = List.of();
    private Set<ResourceLocation> makeable = Set.of();
    private int[] have = new int[0];
    private int locked, scroll;
    @Nullable private ResourceLocation picked;
    private Button make, makeMany;
    private int left, top;
    @Nullable private Runnable tooltip;

    public WorkbenchScreen(BlockPos bench) {
        super(Component.translatable("block.beyondthecosmos.workbench"));
        this.bench = bench;
    }

    @Override protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        int y = top + HEIGHT - 26;
        make = addRenderableWidget(Button.builder(Component.translatable("gui.beyondthecosmos.workbench.make"), button -> make(false))
                .bounds(left + DETAILS_X, y, 60, 20).build());
        makeMany = addRenderableWidget(Button.builder(Component.empty(), button -> make(true))
                .bounds(left + DETAILS_X + 64, y, DETAILS_WIDTH - 64, 20).build());
        refresh();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void tick() {
        var player = minecraft.player;
        if (player == null || !player.isAlive() || minecraft.level == null
                || !minecraft.level.getBlockState(bench).is(WorkbenchContent.WORKBENCH.get()) || !player.canInteractWithBlock(bench, Workbench.EXTRA_REACH)) {
            onClose();
            return;
        }
        refresh();
    }

    private void refresh() {
        var player = minecraft.player;
        if (player == null || minecraft.level == null) return;
        var inventory = player.getInventory();
        all = Workbench.parts(minecraft.level.getRecipeManager());
        var list = new ArrayList<RecipeHolder<WorkbenchRecipe>>();
        var can = new HashSet<ResourceLocation>();
        locked = 0;
        for (var part : all) {
            if (part.value().tab() != tab) continue;
            if (!Workbench.shown(player, part.value())) {
                locked++;
                continue;
            }
            list.add(part);
            if (Workbench.times(inventory, part.value(), 1) == 1) can.add(part.id());
        }
        shown = list;
        makeable = can;
        scroll = Mth.clamp(scroll, 0, maxScroll());
        var part = picked();
        if (part == null) picked = null;
        int stack = part == null ? 1 : Workbench.stackOf(part.value());
        int times = part == null ? 0 : Workbench.times(inventory, part.value(), stack);
        have = new int[part == null ? 0 : part.value().ingredients().size()];
        for (int i = 0; i < have.length; i++) have[i] = Workbench.have(inventory, part.value(), i);
        make.visible = part != null;
        make.active = times >= 1;
        makeMany.visible = part != null && stack > 1;
        makeMany.active = times >= 2;
        makeMany.setMessage(Component.translatable("gui.beyondthecosmos.workbench.make_many", times >= 2 ? times : stack));
    }

    @Nullable private RecipeHolder<WorkbenchRecipe> picked() {
        if (picked != null) for (var part : shown) if (part.id().equals(picked)) return part;
        return null;
    }

    private void make(boolean many) {
        var part = picked();
        if (part != null) PacketDistributor.sendToServer(new Workbench.Make(bench, part.id(), many));
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0) return false;
        for (var t : WorkbenchRecipe.Tab.values()) {
            if (!in(mouseX, mouseY, left + TABS_X, tabY(t), CELL, CELL)) continue;
            if (t != tab) {
                tab = t;
                picked = null;
                scroll = 0;
                click();
                refresh();
            }
            return true;
        }
        int index = cellAt(mouseX, mouseY);
        if (index < 0) return false;
        picked = shown.get(index).id();
        click();
        refresh();
        return true;
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && in(mouseX, mouseY, left + GRID_X, top + LIST_Y, COLUMNS * CELL, ROWS * CELL)) {
            scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, PANEL);
        graphics.renderOutline(left, top, WIDTH, HEIGHT, FRAME);
        graphics.fill(left + 1, top + 1, left + WIDTH - 1, top + 3, ACCENT);
        inset(graphics, left + TABS_X, top + LIST_Y, CELL, ROWS * CELL);
        inset(graphics, left + GRID_X, top + LIST_Y, COLUMNS * CELL, ROWS * CELL);
        inset(graphics, left + DETAILS_X, top + LIST_Y, DETAILS_WIDTH, HEIGHT - LIST_Y - 30);
    }

    private static void inset(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x - 1, y - 1, x + width + 1, y + height + 1, INSET);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (minecraft.player == null) return;
        tooltip = null;
        graphics.drawString(font, title, left + 8, top + 7, TEXT);
        graphics.drawString(font, tabName(tab), left + 8 + font.width(title) + 8, top + 7, DIM);
        tabs(graphics, mouseX, mouseY);
        grid(graphics, mouseX, mouseY);
        details(graphics, mouseX, mouseY);
        if (tooltip != null) tooltip.run();
    }

    private void tabs(GuiGraphics graphics, int mouseX, int mouseY) {
        for (var t : WorkbenchRecipe.Tab.values()) {
            int x = left + TABS_X, y = tabY(t);
            boolean over = in(mouseX, mouseY, x, y, CELL, CELL);
            graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, t == tab ? PICKED : over ? HOVER : CELL_BACK);
            ItemStack icon = icon(t);
            if (!icon.isEmpty()) graphics.renderItem(icon, x + 2, y + 2);
            if (over) tooltip = () -> graphics.renderTooltip(font, tabName(t), mouseX, mouseY);
        }
    }

    private void grid(GuiGraphics graphics, int mouseX, int mouseY) {
        int hovered = cellAt(mouseX, mouseY);
        int first = scroll * COLUMNS, last = Math.min(shown.size(), first + ROWS * COLUMNS);
        for (int i = first; i < last; i++) {
            var part = shown.get(i);
            int x = left + GRID_X + (i - first) % COLUMNS * CELL, y = top + LIST_Y + (i - first) / COLUMNS * CELL;
            graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, part.id().equals(picked) ? PICKED : i == hovered ? HOVER : CELL_BACK);
            ItemStack result = part.value().result();
            graphics.renderItem(result, x + 2, y + 2);
            graphics.renderItemDecorations(font, result, x + 2, y + 2);
            if (!makeable.contains(part.id())) {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 250);
                graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, CANNOT);
                graphics.pose().popPose();
            }
        }
        if (hovered >= 0) {
            ItemStack result = shown.get(hovered).value().result();
            tooltip = () -> graphics.renderTooltip(font, result, mouseX, mouseY);
        }
        if (shown.isEmpty()) {
            int y = top + LIST_Y + 40;
            for (FormattedCharSequence line : font.split(Component.translatable(locked > 0 ? "gui.beyondthecosmos.workbench.all_locked"
                    : "gui.beyondthecosmos.workbench.empty"), COLUMNS * CELL - 12)) {
                graphics.drawCenteredString(font, line, left + GRID_X + COLUMNS * CELL / 2, y, DIM);
                y += 10;
            }
        }
        if (locked > 0) {
            int x = left + TABS_X, y = top + LIST_Y + ROWS * CELL + 4;
            Component text = Component.translatable("gui.beyondthecosmos.workbench.locked", locked);
            graphics.drawString(font, text, x, y, DIM);
            if (in(mouseX, mouseY, x, y - 1, font.width(text), 11))
                tooltip = () -> graphics.renderTooltip(font, font.split(Component.translatable("gui.beyondthecosmos.workbench.locked.tooltip"), 200), mouseX, mouseY);
        }
    }

    private void details(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = left + DETAILS_X, y = top + LIST_Y;
        var part = picked();
        if (part == null) {
            int lineY = y + 50;
            for (FormattedCharSequence line : font.split(Component.translatable("gui.beyondthecosmos.workbench.pick"), DETAILS_WIDTH - 16)) {
                graphics.drawCenteredString(font, line, x + DETAILS_WIDTH / 2, lineY, DIM);
                lineY += 10;
            }
            return;
        }
        var recipe = part.value();
        ItemStack result = recipe.result();
        graphics.fill(x + 2, y + 2, x + 22, y + 22, CELL_BACK);
        graphics.renderItem(result, x + 4, y + 4);
        graphics.renderItemDecorations(font, result, x + 4, y + 4);
        if (in(mouseX, mouseY, x + 2, y + 2, 20, 20)) tooltip = () -> graphics.renderTooltip(font, result, mouseX, mouseY);
        var name = font.split(result.getHoverName(), DETAILS_WIDTH - 30);
        int nameY = name.size() == 1 ? y + 8 : y + 3;
        for (int i = 0; i < Math.min(2, name.size()); i++) graphics.drawString(font, name.get(i), x + 26, nameY + i * 10, TEXT);
        graphics.drawString(font, Component.translatable("gui.beyondthecosmos.workbench.takes"), x + 4, y + 28, ACCENT);
        int rowY = y + 40;
        for (int i = 0; i < recipe.ingredients().size() && i < have.length; i++) {
            var ingredient = recipe.ingredients().get(i);
            int need = ingredient.count();
            row(graphics, x, rowY, cycle(ingredient.ingredient().getItems()), have[i] + "/" + need, have[i] >= need ? ENOUGH : SHORT, mouseX, mouseY);
            rowY += ROW;
        }
        if (recipe.needsBlueprint())
            row(graphics, x, rowY, new ItemStack(recipe.blueprint().get()), Component.translatable("gui.beyondthecosmos.workbench.kept").getString(), DIM, mouseX, mouseY);
    }

    private void row(GuiGraphics graphics, int x, int y, ItemStack stack, String count, int colour, int mouseX, int mouseY) {
        if (!stack.isEmpty()) graphics.renderItem(stack, x + 4, y);
        int countWidth = font.width(count), room = DETAILS_WIDTH - 24 - countWidth - 8;
        String name = stack.isEmpty() ? "?" : stack.getHoverName().getString();
        if (font.width(name) > room) name = font.plainSubstrByWidth(name, room - font.width("...")) + "...";
        graphics.drawString(font, name, x + 24, y + 4, TEXT);
        graphics.drawString(font, count, x + DETAILS_WIDTH - 4 - countWidth, y + 4, colour);
        if (!stack.isEmpty() && in(mouseX, mouseY, x + 2, y - 1, DETAILS_WIDTH - 4, ROW)) tooltip = () -> graphics.renderTooltip(font, stack, mouseX, mouseY);
    }

    private static ItemStack cycle(ItemStack[] items) {
        return items.length == 0 ? ItemStack.EMPTY : items[(int) (System.currentTimeMillis() / 1000 % items.length)];
    }

    private ItemStack icon(WorkbenchRecipe.Tab tab) {
        for (var part : all) if (part.value().tab() == tab) return part.value().result();
        return ItemStack.EMPTY;
    }

    private static Component tabName(WorkbenchRecipe.Tab tab) {
        return Component.translatable("gui.beyondthecosmos.workbench.tab." + tab.getSerializedName());
    }

    private int cellAt(double mouseX, double mouseY) {
        if (!in(mouseX, mouseY, left + GRID_X, top + LIST_Y, COLUMNS * CELL, ROWS * CELL)) return -1;
        int column = (int) (mouseX - left - GRID_X) / CELL, row = (int) (mouseY - top - LIST_Y) / CELL;
        int index = (scroll + row) * COLUMNS + column;
        return index < shown.size() ? index : -1;
    }

    public int[] tabAt(WorkbenchRecipe.Tab tab) { return new int[] {left + TABS_X + CELL / 2, tabY(tab) + CELL / 2}; }
    public int[] partAt(int index) {
        int i = index - scroll * COLUMNS;
        return new int[] {left + GRID_X + i % COLUMNS * CELL + CELL / 2, top + LIST_Y + i / COLUMNS * CELL + CELL / 2};
    }
    public WorkbenchRecipe.Tab tab() { return tab; }
    public List<ResourceLocation> parts() { return shown.stream().map(RecipeHolder::id).toList(); }
    public int locked() { return locked; }
    @Nullable public ResourceLocation pickedPart() { return picked; }

    private int maxScroll() { return Math.max(0, (shown.size() + COLUMNS - 1) / COLUMNS - ROWS); }
    private int tabY(WorkbenchRecipe.Tab tab) { return top + LIST_Y + tab.ordinal() * CELL; }
    private static boolean in(double x, double y, int left, int top, int width, int height) {
        return x >= left && y >= top && x < left + width && y < top + height;
    }
}
