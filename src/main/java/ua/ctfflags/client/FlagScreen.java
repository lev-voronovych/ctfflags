package ua.ctfflags.client;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.team.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;


public class FlagScreen extends Screen {
    private static final int W = 320, H = 220;
    private final FlagPackets.OpenSetup data;
    private EditBox nameBox;
    private String name;
    private int color;
    private int left, top;

    public FlagScreen(FlagPackets.OpenSetup data) {
        super(Component.translatable("ctfflags.gui.title"));
        this.data = data;
        this.name = data.name();
        this.color = data.color();
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        nameBox = new EditBox(font, left + 10, top + 30, 190, 18, Component.translatable("ctfflags.gui.name"));
        nameBox.setMaxLength(32);
        nameBox.setValue(name);
        nameBox.setResponder(s -> name = s);
        addRenderableWidget(nameBox);

        addRenderableWidget(Button.builder(Component.translatable("ctfflags.gui.team"), b -> {
            save();
            Network.CHANNEL.sendToServer(new TeamPackets.Action(TeamAction.REFRESH.ordinal(), ""));
        }).bounds(left + 10, top + 100, 180, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("ctfflags.gui.save"), b -> save())
                .bounds(left + 50, top + H - 26, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("ctfflags.gui.cancel"), b -> onClose())
                .bounds(left + 170, top + H - 26, 100, 20).build());
    }

    private void save() {
        Network.CHANNEL.sendToServer(new FlagPackets.SaveSetup(data.pos(), name, color));
        minecraft.setScreen(null);
    }

    /** Кнопка "Скасувати" та Esc. */
    @Override
    public void onClose() {
        if (data.initial()) Network.CHANNEL.sendToServer(new FlagPackets.CancelSetup(data.pos()));
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() { nameBox.tick(); }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        for (int i = 0; i < FlagColor.values().length; i++) {
            int cx = left + 10 + i * 24, cy = top + 64;
            if (x >= cx && x < cx + 20 && y >= cy && y < cy + 18) {
                color = i;
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.fill(left, top, left + W, top + H, 0xF0181820);
        g.renderOutline(left, top, W, H, 0xFF000000 | FlagColor.byId(color).rgb);
        g.drawCenteredString(font, title, width / 2, top + 6, 0xFFFFFF);
        g.drawString(font, Component.translatable("ctfflags.gui.name"), left + 10, top + 19, 0xAAAAAA);
        g.drawString(font, Component.translatable("ctfflags.gui.color"), left + 10, top + 53, 0xAAAAAA);
        for (FlagColor c : FlagColor.values()) {
            int cx = left + 10 + c.ordinal() * 24, cy = top + 64;
            g.fill(cx, cy, cx + 20, cy + 18, 0xFF000000 | c.rgb);
            g.renderOutline(cx - 1, cy - 1, 22, 20, c.ordinal() == color ? 0xFFFFFFFF : 0xFF555555);
        }
        drawPreview(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawPreview(GuiGraphics g) {
        int rgb = FlagColor.byId(color).rgb;
        int x = left + 210, y = top + 90;
        g.drawString(font, Component.translatable("ctfflags.gui.preview"), x, y, 0xAAAAAA);
        g.fill(x, y + 12, x + 100, y + 88, 0xFF33402B);
        int cx = x + 50, cy = y + 68;
        for (int dy = -16; dy <= 16; dy++) {
            int half = (int) (44 * Math.sqrt(1 - dy * dy / 256.0));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, 0x60000000 | rgb);
            g.fill(cx - half, cy + dy, cx - half + 2, cy + dy + 1, 0xFF000000 | rgb);
            g.fill(cx + half - 2, cy + dy, cx + half, cy + dy + 1, 0xFF000000 | rgb);
        }
        g.fill(cx - 1, y + 18, cx + 2, cy + 2, 0xFF8B6B45);
        g.fill(cx + 2, y + 20, cx + 32, y + 40, 0xFF000000 | rgb);
        g.drawString(font, Component.translatable("ctfflags.gui.radius", data.radius()), x, y + 91, 0x999999);
    }
}
