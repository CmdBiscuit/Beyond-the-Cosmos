package com.beyondthecosmos.client;

import com.beyondthecosmos.client.space.PlanetShowcase;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.PlanetShapeChoice;
import java.util.List;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/** The choice of this world's planets, the first time it is played with the mod. */
public final class PlanetShapeScreen extends Screen {
    private static final int PAD = 8, BUTTON_HEIGHT = 20, LINE = 10;
    private static final double LONGEST_WAIT = 10, COMING_UP = 0.5;

    public record Layout(int title, int subtitle, int cardTop, int cardWidth, int cardHeight, int roundLeft, int cubeLeft,
                         int windowTop, int windowHeight, int wordsTop, int wordsHeight, int buttonTop, int credit) {
        /** From the title's top to the cards; the card's own parts over the window and under it, but for the words; from
         * the cards to the credit's foot; free above and below it all, at the least. */
        private static final int HEADER = 27, OVER_WINDOW = 22, UNDER_WINDOW = 6, UNDER_WORDS = 4, FOOTER = 14, MARGIN = 6;
        private static final int WIDEST_CARD = 230, TALLEST_WINDOW = 150;

        public static Layout of(int width, int height, IntUnaryOperator lines) {
            int between = width >= 400 ? 16 : 8;
            int cardWidth = Math.min(WIDEST_CARD, (width - between - 2 * PAD) / 2);
            int words = lines.applyAsInt(cardWidth - 2 * PAD) * LINE;
            int card = OVER_WINDOW + UNDER_WINDOW + words + UNDER_WORDS + BUTTON_HEIGHT + PAD;
            int window = Math.clamp(height - 2 * MARGIN - HEADER - card - FOOTER, 0, Math.clamp((cardWidth - 2 * PAD) * 3 / 4, 0, TALLEST_WINDOW));
            card += window;
            int top = Math.max(2, (height - HEADER - card - FOOTER) / 2), cards = top + HEADER;
            int windowTop = cards + OVER_WINDOW, wordsTop = windowTop + window + UNDER_WINDOW;
            return new Layout(top, top + 12, cards, cardWidth, card, width / 2 - between / 2 - cardWidth, width / 2 + between / 2,
                    windowTop, window, wordsTop, words, wordsTop + words + UNDER_WORDS, cards + card + 5);
        }
        public int left(PlanetShape shape) { return shape == PlanetShape.ROUND ? roundLeft : cubeLeft; }
        public int windowLeft(PlanetShape shape) { return left(shape) + PAD; }
        public int windowWidth() { return cardWidth - 2 * PAD; }
    }

    private final long opened = System.nanoTime();
    private double upFrom = Double.NaN;
    private Layout layout;

    public PlanetShapeScreen() {
        super(words("title"));
    }
    private static Component words(String key) { return Component.translatable("screen.beyondthecosmos.planets." + key); }
    private static List<FormattedCharSequence> about(Font font, PlanetShape shape, int width) { return font.split(words(shape.key() + "_about"), width); }
    public static Layout layoutFor(Font font, int width, int height) {
        return Layout.of(width, height, across -> Math.max(about(font, PlanetShape.ROUND, across).size(), about(font, PlanetShape.CUBE, across).size()));
    }

    @Override protected void init() {
        layout = layoutFor(font, width, height);
        for (var shape : List.of(PlanetShape.ROUND, PlanetShape.CUBE))
            addRenderableWidget(Button.builder(words("choose_" + shape.key()), button -> choose(shape))
                    .bounds(layout.windowLeft(shape), layout.buttonTop, layout.windowWidth(), BUTTON_HEIGHT).build());
    }

    private void choose(PlanetShape shape) {
        minecraft.setScreen(null);
        PacketDistributor.sendToServer(new PlanetShapeChoice.Choose(shape.key()));
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return true; }

    public Layout layout() { return layout; }
    public boolean settled() { return shown() >= 1; }

    private double seconds() { return (System.nanoTime() - opened) / 1e9; }
    private float shown() { return Double.isNaN(upFrom) ? 0 : (float) Math.clamp((seconds() - upFrom) / COMING_UP, 0, 1); }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        if (Double.isNaN(upFrom) && (PlanetShowcase.ready() || seconds() > LONGEST_WAIT)) upFrom = seconds();
        var moment = PlanetShowcase.after(Double.isNaN(upFrom) ? 0 : seconds() - upFrom);
        graphics.drawCenteredString(font, title, width / 2, layout.title, 0xFFFFFF);
        graphics.drawCenteredString(font, words("subtitle"), width / 2, layout.subtitle, 0xA8B0C0);
        card(graphics, PlanetShape.ROUND, 0x5A9BE6, moment);
        card(graphics, PlanetShape.CUBE, 0xE6B45A, moment);
        graphics.drawCenteredString(font, words("credit"), width / 2, layout.credit, 0xA8B0C0);
    }

    private void card(GuiGraphics graphics, PlanetShape shape, int accent, PlanetShowcase.Moment moment) {
        int left = layout.left(shape), right = left + layout.cardWidth, top = layout.cardTop, middle = left + layout.cardWidth / 2;
        graphics.fill(left, top, right, top + layout.cardHeight, 0xB0101420);
        graphics.fill(left, top, right, top + 2, 0xFF000000 | accent);
        graphics.renderOutline(left, top, layout.cardWidth, layout.cardHeight, 0x60FFFFFF);
        graphics.drawCenteredString(font, words(shape.key()), middle, top + 8, accent);
        int windowLeft = layout.windowLeft(shape), windowWidth = layout.windowWidth();
        if (layout.windowHeight > 0) {
            PlanetShowcase.draw(graphics, shape, windowLeft, layout.windowTop, windowWidth, layout.windowHeight, moment, shown());
            graphics.renderOutline(windowLeft - 1, layout.windowTop - 1, windowWidth + 2, layout.windowHeight + 2, 0x40FFFFFF);
        }
        int y = layout.wordsTop;
        for (FormattedCharSequence line : about(font, shape, windowWidth)) {
            graphics.drawCenteredString(font, line, middle, y, 0xD0D4DC);
            y += LINE;
        }
    }
}
