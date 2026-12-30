package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.client.rocketry.sable.SableStrutView;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.LandingStrutBlock;
import com.beyondthecosmos.rocketry.LandingStrutBlockEntity;
import com.beyondthecosmos.rocketry.LandingStruts;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleFunction;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public final class LandingStrutScreen extends Screen {
    private static final int WIDTH = 232, HEIGHT = 176;
    private int panelWidth = WIDTH;
    private static final int PANEL = 0xF0262A2F, FRAME = 0xFF59616B, INSET = 0xFF16191C, ACCENT = 0xFFB8822F, TEXT = 0xFFE8EAED, DIM = 0xFF98A1AB,
            GOOD = 0xFF7CD67C, WARN = 0xFFFFB43C, BAD = 0xFFE87272;

    private final BlockPos at;
    private final boolean panel;
    @Nullable private final LandingStrutBlock.Size size;
    @Nullable private final Component name;
    private float stiffness, damping, ride;
    private boolean deployed;
    private boolean changed;
    private int left, top;
    private Button deploy;
    @Nullable private Button copy;

    public LandingStrutScreen(BlockPos at, boolean panel) {
        super(Component.translatable(panel ? "gui.beyondthecosmos.landing_legs.title_all" : "gui.beyondthecosmos.landing_legs.title"));
        this.at = at;
        this.panel = panel;
        LandingStrutBlockEntity first = panel ? first() : leg();
        size = panel || first == null ? null : first.size();
        name = panel || first == null ? null : first.getBlockState().getBlock().getName();
        stiffness = first == null ? LandingStrutBlockEntity.STIFFNESS : first.stiffness();
        damping = first == null ? LandingStrutBlockEntity.DAMPING : first.damping();
        ride = first == null ? LandingStrutBlockEntity.RIDE : first.ride();
        deployed = first == null || first.deployed();
        if (panel) {
            boolean anyUp = false;
            for (var leg : legs()) anyUp |= !leg.deployed();
            deployed = !anyUp;
        }
    }

    @Nullable private LandingStrutBlockEntity leg() {
        return minecraft() != null && minecraft().level != null && minecraft().level.getBlockEntity(at) instanceof LandingStrutBlockEntity leg ? leg : null;
    }
    private static Minecraft minecraft() { return Minecraft.getInstance(); }
    private List<LandingStrutBlockEntity> legs() {
        var level = minecraft().level;
        if (level == null || !ModList.get().isLoaded("sable")) return List.of();
        var legs = SableStrutView.legs(level, at);
        return legs == null ? List.of() : legs;
    }
    @Nullable private LandingStrutBlockEntity first() {
        var legs = legs();
        return legs.isEmpty() ? null : legs.get(0);
    }

    @Override protected void init() {
        int legs = legs().size();
        Component copyText = !panel && legs > 1 ? Component.translatable("gui.beyondthecosmos.landing_legs.copy", legs) : null;
        int need = 0;
        for (Component line : lines()) need = Math.max(need, font.width(line) + 22);
        if (copyText != null) need = Math.max(need, font.width(copyText) + 12 + 72 + 52 + 24);
        panelWidth = Math.min(Math.max(WIDTH, need), Math.max(WIDTH, width - 20));
        left = (width - panelWidth) / 2;
        top = (height - HEIGHT) / 2;
        int x = left + 12, w = panelWidth - 24, y = top + 40;
        addRenderableWidget(new Setting(x, y, w, "stiffness", s -> Math.log(s / LandingStrutBlockEntity.MIN_STIFFNESS)
                / Math.log(LandingStrutBlockEntity.MAX_STIFFNESS / LandingStrutBlockEntity.MIN_STIFFNESS),
                v -> snap(LandingStrutBlockEntity.MIN_STIFFNESS * Math.pow(LandingStrutBlockEntity.MAX_STIFFNESS / LandingStrutBlockEntity.MIN_STIFFNESS, v), 0.05),
                0) );
        addRenderableWidget(new Setting(x, y + 26, w, "damping", d -> d, v -> snap(v, 0.05), 1));
        addRenderableWidget(new Setting(x, y + 52, w, "ride", r -> (r - LandingStrutBlockEntity.MIN_RIDE) / (1 - LandingStrutBlockEntity.MIN_RIDE),
                v -> snap(LandingStrutBlockEntity.MIN_RIDE + v * (1 - LandingStrutBlockEntity.MIN_RIDE), 0.05), 2));
        int buttons = top + HEIGHT - 28;
        deploy = addRenderableWidget(Button.builder(deployText(), button -> toggle()).bounds(x, buttons, 68, 20).build());
        deploy.setTooltip(Tooltip.create(Component.translatable(panel ? "gui.beyondthecosmos.landing_legs.deploy_all.tooltip" : "gui.beyondthecosmos.landing_legs.deploy.tooltip")));
        if (copyText != null) {
            copy = addRenderableWidget(Button.builder(copyText, button -> copyToAll()).bounds(x + 72, buttons, w - 72 - 52, 20).build());
            copy.setTooltip(Tooltip.create(Component.translatable("gui.beyondthecosmos.landing_legs.copy.tooltip")));
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose()).bounds(x + w - 48, buttons, 48, 20).build());
    }
    private static float snap(double value, double step) { return (float) (Math.round(value / step) * step); }
    private Component about() {
        if (size != null && name != null) return Component.translatable("gui.beyondthecosmos.landing_legs.about", name,
                (int) size.reach, (int) size.rated, String.format(Locale.ROOT, "%.0f", size.breaksAt));
        return Component.translatable("gui.beyondthecosmos.landing_legs.about_all", legs().size());
    }
    private Component panelHint() {
        return Component.translatable("gui.beyondthecosmos.landing_legs.panel_hint", RocketControlClient.GEAR.getTranslatedKeyMessage());
    }
    private List<Component> lines() {
        List<Component> all = new ArrayList<>(List.of(about(), Component.translatable("gui.beyondthecosmos.landing_legs.hint")));
        if (panel) all.add(panelHint());
        else all.addAll(List.of(Component.translatable("gui.beyondthecosmos.landing_legs.state_up"), Component.translatable("gui.beyondthecosmos.landing_legs.state_folded"),
                Component.translatable("gui.beyondthecosmos.landing_legs.state_air"),
                Component.translatable("gui.beyondthecosmos.landing_legs.state_ground", 100), Component.translatable("gui.beyondthecosmos.landing_legs.state_bottomed", 100)));
        return all;
    }
    public boolean wordsFit() {
        for (Component line : lines()) if (font.width(line) + 20 > panelWidth) return false;
        for (var child : children())
            if (child instanceof AbstractWidget widget && font.width(widget.getMessage()) > widget.getWidth() - 4) return false;
        return true;
    }

    private Component deployText() {
        if (panel) return Component.translatable(deployed ? "gui.beyondthecosmos.landing_legs.down_all" : "gui.beyondthecosmos.landing_legs.up_all");
        return Component.translatable(deployed ? "gui.beyondthecosmos.landing_legs.down" : "gui.beyondthecosmos.landing_legs.up");
    }
    private void toggle() {
        deployed = !deployed;
        deploy.setMessage(deployText());
        send(false, deployed ? 1 : 2);
    }
    private void copyToAll() { send(true, 0); }

    private void send(boolean all, int deploy) {
        PacketDistributor.sendToServer(new LandingStruts.Settings(at, panel, stiffness, damping, ride, all, deploy));
        changed = false;
    }

    @Override public void onClose() {
        if (changed) send(false, 0);
        super.onClose();
    }
    @Override public void removed() {
        if (changed) send(false, 0);
        super.removed();
    }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void tick() {
        var game = minecraft();
        var player = game.player;
        boolean gone;
        if (panel) gone = player == null || !at.equals(RocketControlClient.panel()) || game.level == null
                || !(game.level.getBlockEntity(at) instanceof ControlPanelBlockEntity);
        else {
            var leg = leg();
            gone = player == null || leg == null || !LandingStruts.inReach(player, leg);
        }
        if (gone) onClose();
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (minecraft().options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(graphics);
        graphics.fill(left, top, left + panelWidth, top + HEIGHT, PANEL);
        graphics.renderOutline(left, top, panelWidth, HEIGHT, FRAME);
        graphics.fill(left + 1, top + 1, left + panelWidth - 1, top + 3, ACCENT);
        graphics.fill(left + 11, top + 37, left + panelWidth - 11, top + 37 + 74, INSET);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, title, left + 10, top + 8, TEXT);
        graphics.drawString(font, about(), left + 10, top + 20, DIM);
        var leg = panel ? null : leg();
        if (leg != null) {
            Component state;
            int colour;
            if (!leg.deployed()) {
                state = Component.translatable(leg.side() ? "gui.beyondthecosmos.landing_legs.state_folded" : "gui.beyondthecosmos.landing_legs.state_up");
                colour = DIM;
            } else if (leg.shownLoad <= 0.001f) {
                state = Component.translatable("gui.beyondthecosmos.landing_legs.state_air");
                colour = DIM;
            } else {
                int load = Math.round(leg.shownLoad * 100);
                state = Component.translatable(load >= 100 ? "gui.beyondthecosmos.landing_legs.state_bottomed" : "gui.beyondthecosmos.landing_legs.state_ground", load);
                colour = load >= 100 ? BAD : load > 80 ? WARN : GOOD;
            }
            graphics.drawString(font, state, left + 10, top + 116, colour);
        } else if (panel) {
            graphics.drawString(font, panelHint(), left + 10, top + 116, DIM);
        }
        graphics.drawString(font, Component.translatable("gui.beyondthecosmos.landing_legs.hint"), left + 10, top + 128, 0xFF6E7781);
    }

    private final class Setting extends AbstractSliderButton {
        private final String key;
        private final DoubleFunction<Float> from;
        private final int which;

        Setting(int x, int y, int width, String key, ToDoubleFunction<Float> to, DoubleFunction<Float> from, int which) {
            super(x, y, width, 20, Component.empty(), Mth.clamp(to.applyAsDouble(which == 0 ? stiffness : which == 1 ? damping : ride), 0, 1));
            this.key = key;
            this.from = from;
            this.which = which;
            setTooltip(Tooltip.create(Component.translatable("gui.beyondthecosmos.landing_legs." + key + ".tooltip")));
            updateMessage();
        }
        private float current() { return which == 0 ? stiffness : which == 1 ? damping : ride; }
        @Override protected void updateMessage() {
            int percent = Math.round(current() * 100);
            Component text = which == 2 && size != null
                    ? Component.translatable("gui.beyondthecosmos.landing_legs.ride_blocks", percent, String.format(Locale.ROOT, "%.1f", current() * size.reach))
                    : Component.translatable("gui.beyondthecosmos.landing_legs." + key, percent);
            setMessage(text);
        }
        @Override protected void applyValue() {
            float v = from.apply(value);
            if (which == 0) stiffness = v;
            else if (which == 1) damping = v;
            else ride = v;
            changed = true;
        }
    }
}
