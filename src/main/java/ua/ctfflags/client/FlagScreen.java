package ua.ctfflags.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ua.ctfflags.FlagColor;
import ua.ctfflags.Network;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class FlagScreen extends Screen {
    private static final int W = 320, H = 220, ROWS = 4;
    private final Network.OpenSetup data;
    private final Set<String> allies = new HashSet<>();
    private final List<Button> allyButtons = new ArrayList<>();
    private EditBox nameBox;
    private String name;
    private int color;
    private int scroll;
    private int left, top;

    public FlagScreen(Network.OpenSetup data) {
        super(Component.translatable("ctfflags.gui.title"));
        this.data = data;
        this.name = data.name();
        this.color = data.color();
        data.entries().stream().filter(Network.Entry::declared).forEach(e -> allies.add(e.key()));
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

        allyButtons.clear();
        for (int i = 0; i < ROWS; i++) {
            int row = i;
            allyButtons.add(addRenderableWidget(Button.builder(Component.empty(), b -> toggle(row))
                    .bounds(left + 140, top + 104 + i * 20, 60, 18).build()));
        }
        refresh();

        addRenderableWidget(Button.builder(Component.translatable("ctfflags.gui.save"), b -> save())
                .bounds(left + 50, top + H - 26, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("ctfflags.gui.cancel"), b -> onClose())
                .bounds(left + 170, top + H - 26, 100, 20).build());
    }

    private void toggle(int row) {
        String key = data.entries().get(scroll + row).key();
        if (!allies.remove(key)) allies.add(key);
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < ROWS; i++) {
            Button b = allyButtons.get(i);
            b.visible = scroll + i < data.entries().size();
            if (b.visible) {
                boolean on = allies.contains(data.entries().get(scroll + i).key());
                b.setMessage(Component.translatable(on ? "ctfflags.gui.remove" : "ctfflags.gui.add"));
            }
        }
    }

    private void save() {
        List<String> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        for (Network.Entry e : data.entries()) {
            boolean now = allies.contains(e.key());
            if (now && !e.declared()) added.add(e.key());
            if (!now && e.declared()) removed.add(e.key());
        }
        Network.CHANNEL.sendToServer(new Network.SaveSetup(data.pos(), name, color, added, removed));
        minecraft.setScreen(null);
    }

    /** Кнопка "Скасувати" та Esc. */
    @Override
    public void onClose() {
        if (data.initial()) Network.CHANNEL.sendToServer(new Network.CancelSetup(data.pos()));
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
    public boolean mouseScrolled(double x, double y, double delta) {
        int max = Math.max(0, data.entries().size() - ROWS);
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(delta)));
        refresh();
        return true;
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
        g.drawString(font, Component.translatable("ctfflags.gui.allies"), left + 10, top + 90, 0xAAAAAA);
        if (data.entries().isEmpty()) {
            g.drawString(font, Component.translatable("ctfflags.gui.nobody"), left + 10, top + 108, 0x777777);
        }
        for (int i = 0; i < ROWS && scroll + i < data.entries().size(); i++) {
            Network.Entry e = data.entries().get(scroll + i);
            int y = top + 109 + i * 20;
            boolean on = allies.contains(e.key());
            // ✔ взаємний союз, … чекає на згоду, ! вони вже запропонували
            String mark = on ? (e.declaredBack() ? "✔ " : "… ") : (e.declaredBack() ? "! " : "");
            g.drawString(font, font.plainSubstrByWidth(mark + e.name(), 125), left + 10, y,
                    on && e.declaredBack() ? 0x66FF66 : 0xFFFFFF);
        }
        drawPreview(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawPreview(GuiGraphics g) {
        int rgb = FlagColor.byId(color).rgb;
        int x = left + 210, y = top + 90;
        g.drawString(font, Component.translatable("ctfflags.gui.preview"), x, y, 0xAAAAAA);
        g.fill(x, y + 12, x + 100, y + 96, 0xFF33402B);
        int cx = x + 50, cy = y + 76;
        for (int dy = -16; dy <= 16; dy++) {
            int half = (int) (44 * Math.sqrt(1 - dy * dy / 256.0));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, 0x60000000 | rgb);
            g.fill(cx - half, cy + dy, cx - half + 2, cy + dy + 1, 0xFF000000 | rgb);
            g.fill(cx + half - 2, cy + dy, cx + half, cy + dy + 1, 0xFF000000 | rgb);
        }
        g.fill(cx - 1, y + 20, cx + 2, cy + 2, 0xFF8B6B45);
        g.fill(cx + 2, y + 22, cx + 32, y + 42, 0xFF000000 | rgb);
        g.drawString(font, Component.translatable("ctfflags.gui.radius", data.radius()), x, y + 100, 0x999999);
    }
}
