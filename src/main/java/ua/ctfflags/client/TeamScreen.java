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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Меню команд: вкладки, пошук, список із кнопками. */
public class TeamScreen extends Screen {
    private static final int W = 360, H = 230, ROWS = 5;
    private static final String[] TABS = {"mine", "teams", "players", "allies", "requests"};

    private record Act(String label, TeamAction action, String arg) {}
    private record Row(String search, Component text, int color, List<Act> acts) {}

    private CompoundTag view;
    private int tab, scroll, left, top;
    private String search = "", newName = "";
    /** Небезпечні дії потребують другого натискання. */
    private Act confirm;
    private final List<Row> rows = new ArrayList<>();

    public TeamScreen(CompoundTag view) {
        super(Component.translatable("ctfflags.team.title"));
        this.view = view;
    }

    public void update(CompoundTag newView) {
        view = newView;
        confirm = null;
        rebuildWidgets();
    }

    private boolean hasTeam() { return !view.getString("myTeam").isEmpty(); }
    private boolean leader() { return view.getInt("role") == 2; }
    private boolean officer() { return view.getInt("role") >= 1; }

    private void send(TeamAction action, String arg) {
        Network.CHANNEL.sendToServer(new TeamPackets.Action(action.ordinal(), arg));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            Button b = addRenderableWidget(Button.builder(Component.translatable("ctfflags.team.tab." + TABS[i]), x -> {
                tab = index;
                scroll = 0;
                confirm = null;
                rebuildWidgets();
            }).bounds(left + 6 + i * 70, top + 20, 68, 18).build());
            b.active = i != tab;
        }

        if (tab == 0 && !hasTeam()) {
            EditBox name = new EditBox(font, left + 10, top + 46, 220, 18, Component.translatable("ctfflags.team.name"));
            name.setMaxLength(24);
            name.setValue(newName);
            name.setHint(Component.translatable("ctfflags.team.name"));
            name.setResponder(s -> newName = s);
            addRenderableWidget(name);
            addRenderableWidget(Button.builder(Component.translatable("ctfflags.team.create"),
                    b -> send(TeamAction.CREATE, newName)).bounds(left + 240, top + 46, 100, 18).build());
        } else {
            EditBox box = new EditBox(font, left + 10, top + 46, W - 20, 18, Component.translatable("ctfflags.team.search"));
            box.setValue(search);
            box.setHint(Component.translatable("ctfflags.team.search"));
            box.setResponder(s -> {
                if (s.equals(search)) return;
                search = s;
                scroll = 0;
                rebuildWidgets();
                setFocused(children().stream().filter(c -> c instanceof EditBox).findFirst().orElse(null));
            });
            addRenderableWidget(box);
        }

        buildRows();
        scroll = Math.max(0, Math.min(scroll, rows.size() - ROWS));
        for (int i = 0; i < ROWS && scroll + i < rows.size(); i++) {
            int x = left + W - 8;
            List<Act> acts = rows.get(scroll + i).acts();
            for (int a = acts.size() - 1; a >= 0; a--) {
                Act act = acts.get(a);
                x -= 66;
                String label = act.equals(confirm) ? "confirm" : act.label();
                addRenderableWidget(Button.builder(Component.translatable("ctfflags.team.btn." + label), b -> press(act))
                        .bounds(x, top + 70 + i * 22, 64, 18).build());
            }
        }

        if (tab == 0 && leader()) {
            for (FlagColor c : FlagColor.values()) {
                addRenderableWidget(Button.builder(Component.literal("■").withStyle(c.chat),
                        b -> send(TeamAction.COLOR, c.getSerializedName()))
                        .bounds(left + 10 + c.ordinal() * 20, top + H - 46, 18, 18).build());
            }
        }
        if (tab == 0 && hasTeam()) {
            bottom(new Act("leave", TeamAction.LEAVE, ""), left + 10);
            if (leader()) bottom(new Act("disband", TeamAction.DISBAND, ""), left + 100);
        }
        addRenderableWidget(Button.builder(Component.translatable("ctfflags.team.btn.refresh"),
                b -> send(TeamAction.REFRESH, "")).bounds(left + W - 160, top + H - 24, 74, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("ctfflags.team.btn.close"),
                b -> onClose()).bounds(left + W - 82, top + H - 24, 74, 18).build());
    }

    private void bottom(Act act, int x) {
        String label = act.equals(confirm) ? "confirm" : act.label();
        addRenderableWidget(Button.builder(Component.translatable("ctfflags.team.btn." + label), b -> press(act))
                .bounds(x, top + H - 24, 86, 18).build());
    }

    private void press(Act act) {
        boolean dangerous = switch (act.action()) {
            case LEAVE, DISBAND, KICK, TRANSFER, ALLY_BREAK -> true;
            default -> false;
        };
        if (dangerous && !act.equals(confirm)) {
            confirm = act;
            rebuildWidgets();
            return;
        }
        confirm = null;
        send(act.action(), act.arg());
    }

    private List<CompoundTag> list(String key) {
        List<CompoundTag> out = new ArrayList<>();
        for (Tag t : view.getList(key, Tag.TAG_COMPOUND)) out.add((CompoundTag) t);
        return out;
    }

    private void buildRows() {
        rows.clear();
        String mine = view.getString("myTeam");
        if (tab == 0) {
            for (CompoundTag m : list("members")) {
                List<Act> acts = new ArrayList<>();
                String id = m.getString("id");
                int role = m.getInt("role");
                if (!m.getBoolean("self")) {
                    if (leader()) {
                        acts.add(role == 0 ? new Act("promote", TeamAction.PROMOTE, id)
                                : new Act("demote", TeamAction.DEMOTE, id));
                        acts.add(new Act("transfer", TeamAction.TRANSFER, id));
                    }
                    if (leader() || (officer() && role == 0)) acts.add(new Act("kick", TeamAction.KICK, id));
                }
                Component text = Component.literal(m.getString("name") + " · ")
                        .append(Component.translatable("ctfflags.team.role." + role));
                add(m.getString("name"), text, m.getBoolean("online") ? 0xFFFFFF : 0x888888, acts);
            }
        }
        if (tab == 1 || tab == 3 || tab == 4) {
            for (CompoundTag t : list("teams")) {
                String id = t.getString("id");
                if (id.equals(mine)) continue;
                int relation = t.getInt("relation");
                List<Act> acts = new ArrayList<>();
                String status = "";
                if (tab == 1) {
                    if (!hasTeam()) {
                        if (t.getBoolean("invitedMe")) {
                            acts.add(new Act("accept", TeamAction.ACCEPT_INVITE, id));
                            acts.add(new Act("decline", TeamAction.DECLINE_INVITE, id));
                        } else if (!t.getBoolean("requested")) {
                            acts.add(new Act("join", TeamAction.JOIN_REQUEST, id));
                        } else {
                            status = "sent";
                        }
                    }
                } else if (tab == 3) {
                    if (!hasTeam()) continue;
                    if (relation == 1) status = "allied";
                    if (relation == 2) status = "offers";
                    if (relation == 3) status = "pending";
                    if (leader()) {
                        if (relation == 0) acts.add(new Act("propose", TeamAction.ALLY_PROPOSE, id));
                        if (relation == 1) acts.add(new Act("break", TeamAction.ALLY_BREAK, id));
                        if (relation == 2) acts.add(new Act("accept", TeamAction.ALLY_ACCEPT, id));
                        if (relation >= 2) acts.add(new Act("decline", TeamAction.ALLY_DECLINE, id));
                    }
                } else {
                    // Вкладка "Запити": запрошення мені та пропозиції союзу.
                    if (t.getBoolean("invitedMe")) {
                        status = "invites";
                        acts.add(new Act("accept", TeamAction.ACCEPT_INVITE, id));
                        acts.add(new Act("decline", TeamAction.DECLINE_INVITE, id));
                    } else if (relation == 2 && leader()) {
                        status = "offers";
                        acts.add(new Act("accept", TeamAction.ALLY_ACCEPT, id));
                        acts.add(new Act("decline", TeamAction.ALLY_DECLINE, id));
                    } else {
                        continue;
                    }
                }
                var text = Component.literal(t.getString("name") + " (" + t.getInt("count") + ")");
                if (!status.isEmpty()) text.append(" · ").append(Component.translatable("ctfflags.team.status." + status));
                add(t.getString("name"), text, FlagColor.byId(t.getInt("color")).rgb, acts);
            }
        }
        if (tab == 2 && officer()) {
            for (CompoundTag p : list("players")) {
                boolean invited = p.getBoolean("invited");
                add(p.getString("name"), Component.literal(p.getString("name")), 0xFFFFFF,
                        invited ? List.of() : List.of(new Act("invite", TeamAction.INVITE, p.getString("id"))));
            }
        }
        if (tab == 4 && officer()) {
            for (CompoundTag r : list("requests")) {
                String id = r.getString("id");
                add(r.getString("name"), Component.translatable("ctfflags.team.wants", r.getString("name")), 0xFFFFFF,
                        List.of(new Act("accept", TeamAction.ACCEPT_JOIN, id), new Act("decline", TeamAction.DENY_JOIN, id)));
            }
        }
        // Активні союзи та запити вгорі.
        if (tab == 3) rows.sort((a, b) -> Integer.compare(b.acts().size(), a.acts().size()));
    }

    private void add(String name, Component text, int color, List<Act> acts) {
        boolean matches = hasTeam() || tab != 0;
        if (matches && name.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))) {
            rows.add(new Row(name, text, color, acts));
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        int next = Math.max(0, Math.min(rows.size() - ROWS, scroll - (int) Math.signum(delta)));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void tick() {
        children().forEach(c -> {
            if (c instanceof EditBox box) box.tick();
        });
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.fill(left, top, left + W, top + H, 0xF0181820);
        g.renderOutline(left, top, W, H, 0xFF888888);
        g.drawCenteredString(font, title, width / 2, top + 7, 0xFFFFFF);
        for (int i = 0; i < ROWS && scroll + i < rows.size(); i++) {
            Row row = rows.get(scroll + i);
            int room = W - 20 - row.acts().size() * 66;
            g.drawString(font, font.plainSubstrByWidth(row.text().getString(), room),
                    left + 10, top + 75 + i * 22, row.color());
        }
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("ctfflags.team.empty"), left + 10, top + 75, 0x777777);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }
}
