package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.PhoneIdeas;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.FormattedCharSequence;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

final class PhoneIdeaHistory extends AbstractScrollArea {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM HH:mm");
    private record Entry(String label, List<FormattedCharSequence> lines, boolean admin) {
        int height() { return 31 + 13 * lines.size(); }
    }

    private final Font font;
    private final PhoneTheme theme;
    private final List<Entry> entries = new ArrayList<>();

    PhoneIdeaHistory(int x, int y, int width, int height, Font font, PhoneTheme theme, PhoneIdeas.Discussion thread) {
        super(x, y, width, height, PhoneTheme.label("Обсуждение идеи"), defaultSettings(6));
        this.font = font;
        this.theme = theme;
        var topic = thread.topic();
        add(topic.nick() + " · " + topic.room(), topic.body(), false);
        for (var reply : thread.replies()) {
            String name = reply.admin() ? "TurboMobile" : topic.nick();
            String time = DATE.format(Instant.ofEpochSecond(reply.at()).atZone(ZoneId.systemDefault()));
            add(name + " · " + time, reply.body(), reply.admin());
        }
        setScrollAmount(maxScrollAmount());
    }

    private void add(String label, String body, boolean admin) {
        entries.add(new Entry(label, font.split(PhoneTheme.label(body), getWidth() - 28), admin));
    }

    @Override protected int contentHeight() { return entries.stream().mapToInt(Entry::height).sum(); }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        int x = getX(), y = getY();
        PhoneButton.rounded(graphics, x, y, getWidth(), getHeight(), 9, theme.surface());
        graphics.enableScissor(x, y, x + getWidth(), y + getHeight());
        int top = y - (int) scrollAmount();
        for (var entry : entries) {
            int height = entry.height();
            if (top + height >= y && top < y + getHeight()) {
                PhoneButton.rounded(graphics, x + 3, top + 2, getWidth() - 12, height - 4, 8, theme.card());
                PhoneTypography.left(graphics, font, entry.label(), x + 12, top + 8, 10, getWidth() - 28,
                        entry.admin() ? theme.accent() : theme.muted());
                int lineY = top + 24;
                for (var line : entry.lines()) {
                    PhoneTypography.draw(graphics, font, line, x + 12, lineY, theme.text());
                    lineY += 13;
                }
            }
            top += height;
        }
        graphics.disableScissor();
        extractScrollbar(graphics, mouseX, mouseY);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        return isMouseOver(event.x(), event.y()) && updateScrolling(event) || super.mouseClicked(event, doubleClick);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        int amount = switch (event.key()) {
            case InputConstants.KEY_UP -> -39;
            case InputConstants.KEY_DOWN -> 39;
            case InputConstants.KEY_PAGEUP -> -getHeight();
            case InputConstants.KEY_PAGEDOWN -> getHeight();
            default -> 0;
        };
        if (amount == 0) return false;
        setScrollAmount(scrollAmount() + amount);
        return true;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput narration) {
        defaultButtonNarrationText(narration);
    }
}
