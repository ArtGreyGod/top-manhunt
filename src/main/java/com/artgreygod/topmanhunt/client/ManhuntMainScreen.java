package com.artgreygod.topmanhunt.client;

import com.artgreygod.topmanhunt.client.ui.FlatButton;
import com.artgreygod.topmanhunt.client.ui.GuiText;
import com.artgreygod.topmanhunt.client.ui.UiDraw;
import com.artgreygod.topmanhunt.config.SettingsLayout;
import com.artgreygod.topmanhunt.config.SettingsRegistry;
import com.artgreygod.topmanhunt.net.GuiSyncData;
import com.artgreygod.topmanhunt.net.HudSyncData;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;
import net.minecraft.text.StringRenderable;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The TOP Manhunt control panel: teams, rules, tracking/HUD, world, presets and hosts, plus match controls.
 * Hosts edit; everyone else gets a read-only view (PERM-7). All state comes from the server's GUI sync.
 */
@Environment(EnvType.CLIENT)
public class ManhuntMainScreen extends Screen {
    public enum Tab {
        TEAMS, RULES, TRACKING, WORLD, PRESETS, HOSTS;

        String label() {
            return GuiText.tr("top-manhunt.gui.tab." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static final int ROW_H = 20;
    private static final int CTRL_W = 132;
    private static final int BTN_H = 16;
    private static final long FEEDBACK_MS = 8000L;
    private static final long CONFIRM_MS = 4000L;

    private static Tab lastTab = Tab.TEAMS;

    private Tab activeTab = lastTab;
    private int scrollRow = 0;
    private int maxScroll = 0;
    private int randomizeRunnerCount = 1;

    private String editingKey = null;
    private String draftText = "";
    private TextFieldWidget inputField;
    private final List<int[]> fieldBoxes = new ArrayList<int[]>();

    private String confirmAction = null;
    private long confirmUntil = 0L;

    private GuiSyncData lastSeenData = null;
    private String statusText = "";
    private boolean statusError = false;
    private long statusUntil = 0L;
    private long lastResyncRequestMs = 0L;
    private boolean draggingScrollbar = false;

    // Layout (computed in computeLayout)
    private int px;
    private int pw;
    private int top;
    private int bottom;
    private int tabsY;
    private int toolbarY;
    private int listTop;
    private int listBottom;
    private int footerY;
    private int visibleRows;

    private final List<Row> rows = new ArrayList<Row>();

    public ManhuntMainScreen() {
        super(new TranslatableText("top-manhunt.gui.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public void refreshFromSync() {
        if (this.inputField != null) {
            this.draftText = this.inputField.getText();
        }
        if (this.client != null) {
            this.init(this.client, this.width, this.height);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.inputField != null) {
            this.inputField.tick();
        }
        long now = System.currentTimeMillis();
        if (confirmAction != null && now > confirmUntil) {
            confirmAction = null;
            refreshFromSync();
        }
        // Keep the snapshot fresh if the match state changed underneath us (e.g. another host started it).
        GuiSyncData data = ClientState.getGuiData();
        HudSyncData hud = ClientState.getHudData();
        if (data != null && hud != null && !hud.matchState.equals(data.matchState) && now - lastResyncRequestMs > 1000L) {
            lastResyncRequestMs = now;
            ClientNetworking.sendRequestGuiSync(false);
        }
    }

    // ------------------------------------------------------------------
    // Layout & widget construction
    // ------------------------------------------------------------------

    private void computeLayout(GuiSyncData data) {
        pw = Math.min(560, this.width - 16);
        px = (this.width - pw) / 2;
        top = 6;
        bottom = this.height - 6;
        tabsY = top + 26;
        boolean toolbar = data != null && hasToolbar(data);
        toolbarY = tabsY + 22;
        listTop = toolbar ? toolbarY + 24 : tabsY + 22;
        footerY = bottom - 22;
        listBottom = footerY - 16;
        visibleRows = Math.max(1, (listBottom - listTop) / ROW_H);
    }

    @Override
    protected void init() {
        super.init();
        this.inputField = null;
        this.fieldBoxes.clear();
        this.rows.clear();
        GuiSyncData data = ClientState.getGuiData();
        if (data == null) {
            ClientNetworking.sendRequestGuiSync(false);
        }
        noteFeedback(data);
        computeLayout(data);

        // Tabs
        int tx = px + 8;
        for (final Tab t : Tab.values()) {
            int w = this.textRenderer.getWidth(t.label()) + 14;
            this.addButton(new FlatButton(tx, tabsY, w, BTN_H, t.label(), FlatButton.Style.TAB, b -> switchTab(t))
                    .selected(t == activeTab));
            tx += w + 2;
        }

        if (data == null) {
            addFooter(null);
            return;
        }

        buildRows(data);
        maxScroll = Math.max(0, rows.size() - visibleRows);
        scrollRow = Math.max(0, Math.min(scrollRow, maxScroll));
        int rowX = px + 8;
        int rowW = pw - 16 - 8; // leave room for the scrollbar
        for (int i = 0; i < visibleRows; i++) {
            int idx = scrollRow + i;
            if (idx >= rows.size()) {
                break;
            }
            rows.get(idx).build(rowX, listTop + i * ROW_H, rowW);
        }

        buildToolbar(data);
        addFooter(data);
    }

    private void switchTab(Tab t) {
        if (activeTab != t) {
            activeTab = t;
            lastTab = t;
            scrollRow = 0;
            editingKey = null;
            draftText = "";
            confirmAction = null;
            init(client, width, height);
        }
    }

    private void rebuild() {
        init(client, width, height);
    }

    private void noteFeedback(GuiSyncData data) {
        if (data == null || data == lastSeenData) {
            return;
        }
        lastSeenData = data;
        String fb = GuiText.feedback(data);
        if (!fb.isEmpty()) {
            statusText = fb;
            statusError = data.feedbackError;
            statusUntil = System.currentTimeMillis() + FEEDBACK_MS;
        }
    }

    private boolean isEditingSettingsTab() {
        return activeTab == Tab.RULES || activeTab == Tab.TRACKING || activeTab == Tab.WORLD;
    }

    private static boolean isActiveState(String state) {
        return "COUNTDOWN".equals(state) || "HEAD_START".equals(state) || "RUNNING".equals(state) || "PAUSED".equals(state);
    }

    private boolean confirmArmed(String action) {
        return action.equals(confirmAction) && System.currentTimeMillis() <= confirmUntil;
    }

    /** First press arms the confirmation; a second press within a few seconds performs the action. */
    private boolean confirmOrArm(String action) {
        if (confirmArmed(action)) {
            confirmAction = null;
            return true;
        }
        confirmAction = action;
        confirmUntil = System.currentTimeMillis() + CONFIRM_MS;
        rebuild();
        return false;
    }

    private TextFieldWidget makeField(int x, int y, int w, int maxLen, String text, final String hint, boolean editable) {
        final TextFieldWidget f = new TextFieldWidget(this.textRenderer, x + 5, y + 4, w - 10, 10, LiteralText.EMPTY);
        f.setHasBorder(false);
        f.setMaxLength(maxLen);
        f.setText(text == null ? "" : text);
        f.setEditable(editable);
        f.setEditableColor(0xE8EBF0);
        f.setSuggestion(f.getText().isEmpty() ? hint : "");
        f.setChangedListener(s -> f.setSuggestion(s.isEmpty() ? hint : ""));
        fieldBoxes.add(new int[]{x, y, x + w, y + BTN_H});
        this.addButton(f);
        this.inputField = f;
        return f;
    }

    // ------------------------------------------------------------------
    // Toolbar (per tab, above the list)
    // ------------------------------------------------------------------

    private boolean hasToolbar(GuiSyncData data) {
        switch (activeTab) {
            case TEAMS:
                return "LOBBY".equals(data.matchState);
            case WORLD:
                return true;
            case PRESETS:
                return data.canChangeSettings;
            case HOSTS:
                return data.isMainHost;
            default:
                return false;
        }
    }

    private void buildToolbar(final GuiSyncData data) {
        if (!hasToolbar(data)) {
            return;
        }
        int x = px + 8;
        int right = px + pw - 8;
        int y = toolbarY;
        boolean lobby = "LOBBY".equals(data.matchState);

        if (activeTab == Tab.TEAMS) {
            if (data.canAssignTeams) {
                int labelW = this.textRenderer.getWidth(GuiText.tr("top-manhunt.gui.teams.runner_count")) + 6;
                int sx = x + labelW;
                this.addButton(new FlatButton(sx, y, 16, BTN_H, "-", FlatButton.Style.NORMAL, b -> {
                    randomizeRunnerCount = Math.max(1, randomizeRunnerCount - 1);
                    rebuild();
                }).enabled(lobby && randomizeRunnerCount > 1));
                this.addButton(new FlatButton(sx + 40, y, 16, BTN_H, "+", FlatButton.Style.NORMAL, b -> {
                    randomizeRunnerCount = Math.min(99, randomizeRunnerCount + 1);
                    rebuild();
                }).enabled(lobby));
                String shuffle = GuiText.tr("top-manhunt.gui.teams.randomize");
                int bw = this.textRenderer.getWidth(shuffle) + 16;
                this.addButton(new FlatButton(sx + 62, y, bw, BTN_H, shuffle, FlatButton.Style.NORMAL,
                        b -> ClientNetworking.sendGuiAction("TEAM_RANDOMIZE", Integer.toString(randomizeRunnerCount), "", ""))
                        .enabled(lobby)
                        .tooltip(GuiText.tr("top-manhunt.gui.teams.randomize.tooltip", Integer.toString(randomizeRunnerCount))));
            } else {
                String run = GuiText.tr("top-manhunt.gui.teams.ask_runner");
                String hunt = GuiText.tr("top-manhunt.gui.teams.ask_hunter");
                int w1 = this.textRenderer.getWidth(run) + 16;
                int w2 = this.textRenderer.getWidth(hunt) + 16;
                int lx = right - w1 - w2 - 4;
                this.addButton(new FlatButton(lx, y, w1, BTN_H, run, FlatButton.Style.NORMAL,
                        b -> ClientNetworking.sendGuiAction("TEAM_REQUEST", "runner", "", "")).textColor(UiDraw.RUNNER));
                this.addButton(new FlatButton(lx + w1 + 4, y, w2, BTN_H, hunt, FlatButton.Style.NORMAL,
                        b -> ClientNetworking.sendGuiAction("TEAM_REQUEST", "hunter", "", "")).textColor(UiDraw.HUNTER));
            }
        } else if (activeTab == Tab.WORLD) {
            if (data.isMainHost || data.isCoHost) {
                String check = GuiText.tr("top-manhunt.gui.world.check");
                int bw = this.textRenderer.getWidth(check) + 16;
                this.addButton(new FlatButton(right - bw, y, bw, BTN_H, check, FlatButton.Style.NORMAL,
                        b -> ClientNetworking.sendGuiAction("BORDER_CHECK", "", "", ""))
                        .tooltip(GuiText.tr("top-manhunt.gui.world.check.tooltip")));
            }
        } else if (activeTab == Tab.PRESETS) {
            String save = GuiText.tr("top-manhunt.gui.presets.save");
            int bw = this.textRenderer.getWidth(save) + 16;
            int fw = right - x - bw - 4;
            makeField(x, y, fw, 64, draftText, GuiText.tr("top-manhunt.gui.presets.name_hint"), true);
            this.addButton(new FlatButton(right - bw, y, bw, BTN_H, save, FlatButton.Style.PRIMARY, b -> submitToolbarInput()));
        } else if (activeTab == Tab.HOSTS) {
            String add = GuiText.tr("top-manhunt.gui.hosts.add");
            boolean armed = confirmArmed("transfer");
            String transfer = GuiText.tr(armed ? "top-manhunt.gui.confirm" : "top-manhunt.gui.hosts.transfer");
            int w1 = this.textRenderer.getWidth(add) + 16;
            int w2 = Math.max(this.textRenderer.getWidth(GuiText.tr("top-manhunt.gui.hosts.transfer")),
                    this.textRenderer.getWidth(GuiText.tr("top-manhunt.gui.confirm"))) + 16;
            int fw = right - x - w1 - w2 - 8;
            makeField(x, y, fw, 16, draftText, GuiText.tr("top-manhunt.gui.hosts.name_hint"), true);
            this.addButton(new FlatButton(right - w1 - w2 - 4, y, w1, BTN_H, add, FlatButton.Style.PRIMARY, b -> submitToolbarInput()));
            this.addButton(new FlatButton(right - w2, y, w2, BTN_H, transfer,
                    armed ? FlatButton.Style.DANGER : FlatButton.Style.NORMAL, b -> {
                String target = inputField == null ? "" : inputField.getText().trim();
                if (target.isEmpty()) {
                    return;
                }
                draftText = target;
                if (confirmOrArm("transfer")) {
                    draftText = "";
                    ClientNetworking.sendGuiAction("HOST_TRANSFER", target, "", "");
                }
            }).tooltip(GuiText.tr("top-manhunt.gui.hosts.transfer.tooltip")));
        }
    }

    private void submitToolbarInput() {
        if (inputField == null) {
            return;
        }
        String text = inputField.getText().trim();
        if (text.isEmpty()) {
            return;
        }
        draftText = "";
        if (activeTab == Tab.PRESETS) {
            ClientNetworking.sendGuiAction("PRESET_SAVE", text, "", "");
        } else if (activeTab == Tab.HOSTS) {
            ClientNetworking.sendGuiAction("COHOST_ADD", text, "", "");
        }
    }

    // ------------------------------------------------------------------
    // Footer: match controls + navigation
    // ------------------------------------------------------------------

    private void addFooter(final GuiSyncData data) {
        int x = px + 8;
        int right = px + pw - 8;
        int y = footerY;

        String done = GuiText.tr("top-manhunt.gui.done");
        String hudLayout = GuiText.tr("top-manhunt.gui.hud_layout");
        int dw = Math.max(50, this.textRenderer.getWidth(done) + 16);
        int hw = this.textRenderer.getWidth(hudLayout) + 16;
        this.addButton(new FlatButton(right - dw, y, dw, BTN_H, done, FlatButton.Style.NORMAL, b -> onClose()));
        this.addButton(new FlatButton(right - dw - hw - 4, y, hw, BTN_H, hudLayout, FlatButton.Style.NORMAL, b -> {
            if (client != null) {
                client.openScreen(new ClientOptionsScreen(ManhuntMainScreen.this));
            }
        }).tooltip(GuiText.tr("top-manhunt.gui.hud_layout.tooltip")));

        if (data == null) {
            return;
        }
        String state = data.matchState;
        boolean lobby = "LOBBY".equals(state);
        boolean paused = "PAUSED".equals(state);
        boolean active = isActiveState(state);

        if (lobby && data.canStartMatch) {
            x = footerButton(x, y, GuiText.tr("top-manhunt.gui.match.start"), FlatButton.Style.PRIMARY, true,
                    () -> ClientNetworking.sendGuiAction("START", "", "", ""),
                    GuiText.tr("top-manhunt.gui.match.start.tooltip"));
        }
        if (active && data.canPauseResume) {
            x = footerButton(x, y, GuiText.tr(paused ? "top-manhunt.gui.match.resume" : "top-manhunt.gui.match.pause"),
                    paused ? FlatButton.Style.PRIMARY : FlatButton.Style.NORMAL, true,
                    () -> ClientNetworking.sendGuiAction(paused ? "RESUME" : "PAUSE", "", "", ""), null);
        }
        if (active && data.canEndMatch) {
            boolean armed = confirmArmed("end");
            x = footerButton(x, y, GuiText.tr(armed ? "top-manhunt.gui.confirm" : "top-manhunt.gui.match.end"),
                    FlatButton.Style.DANGER, true, () -> {
                        if (confirmOrArm("end")) {
                            ClientNetworking.sendGuiAction("END", "", "", "");
                        }
                    }, GuiText.tr("top-manhunt.gui.match.end.tooltip"));
        }
        if (!active && data.canRegenerateWorld) {
            boolean armed = confirmArmed("regen");
            x = footerButton(x, y, GuiText.tr(data.worldRegenPending ? "top-manhunt.gui.match.regen_pending"
                            : (armed ? "top-manhunt.gui.confirm" : "top-manhunt.gui.match.regen")),
                    FlatButton.Style.DANGER, !data.worldRegenPending, () -> {
                        if (confirmOrArm("regen")) {
                            ClientNetworking.sendGuiAction("REGEN_WORLD", "", "", "");
                        }
                    }, GuiText.tr("top-manhunt.gui.match.regen.tooltip"));
        }
        if (!lobby && data.canReset) {
            boolean armed = confirmArmed("reset");
            final boolean needsConfirm = active;
            x = footerButton(x, y, GuiText.tr(armed ? "top-manhunt.gui.confirm"
                            : (active ? "top-manhunt.gui.match.reset" : "top-manhunt.gui.match.back_to_lobby")),
                    active ? FlatButton.Style.DANGER : FlatButton.Style.PRIMARY, true, () -> {
                        if (!needsConfirm || confirmOrArm("reset")) {
                            ClientNetworking.sendGuiAction("RESET", "", "", "");
                        }
                    }, GuiText.tr("top-manhunt.gui.match.reset.tooltip"));
        }
    }

    private int footerButton(int x, int y, String label, FlatButton.Style style, boolean enabled, final Runnable action, String tooltip) {
        int w = Math.max(56, this.textRenderer.getWidth(label) + 18);
        FlatButton b = new FlatButton(x, y, w, BTN_H, label, style, btn -> action.run()).enabled(enabled);
        if (tooltip != null) {
            b.tooltip(tooltip);
        }
        this.addButton(b);
        return x + w + 4;
    }

    // ------------------------------------------------------------------
    // Rows
    // ------------------------------------------------------------------

    private abstract class Row {
        /** Adds this row's widgets; only called for rows inside the visible window. */
        void build(int x, int y, int w) {
        }

        abstract void draw(MatrixStack m, int x, int y, int w, boolean hovered);

        /** Tooltip shown when hovering the row's label area, or null. */
        List<StringRenderable> tooltip() {
            return null;
        }

        boolean hoverable() {
            return false;
        }
    }

    private final class HeaderRow extends Row {
        final String title;
        final String count;
        final int color;

        HeaderRow(String title, String count, int color) {
            this.title = title;
            this.count = count;
            this.color = color;
        }

        @Override
        void draw(MatrixStack m, int x, int y, int w, boolean hovered) {
            int ty = y + ROW_H - 12;
            String t = title.toUpperCase(Locale.ROOT);
            textRenderer.drawWithShadow(m, t, x + 2, ty, color);
            int lineStart = x + 2 + textRenderer.getWidth(t) + 6;
            if (count != null && !count.isEmpty()) {
                textRenderer.drawWithShadow(m, count, lineStart, ty, UiDraw.DIM);
                lineStart += textRenderer.getWidth(count) + 6;
            }
            if (lineStart < x + w) {
                UiDraw.hLine(m, lineStart, x + w, ty + 4, UiDraw.DIVIDER);
            }
        }
    }

    private final class TextRow extends Row {
        final String text;
        final int color;

        TextRow(String text, int color) {
            this.text = text;
            this.color = color;
        }

        @Override
        void draw(MatrixStack m, int x, int y, int w, boolean hovered) {
            textRenderer.drawWithShadow(m, textRenderer.trimToWidth(text, w - 8), x + 6, y + 6, color);
        }
    }

    private void drawPlayerIdentity(MatrixStack m, String name, int x, int y, boolean dimmed, int nameColor, String suffix, int suffixColor) {
        UiDraw.face(m, name, x + 4, y + 4, 12, dimmed);
        textRenderer.drawWithShadow(m, name, x + 21, y + 6, nameColor);
        int after = x + 21 + textRenderer.getWidth(name) + 6;
        if (suffix != null && !suffix.isEmpty()) {
            textRenderer.drawWithShadow(m, suffix, after, y + 6, suffixColor);
        }
    }

    private String selfName() {
        return client != null && client.player != null ? client.player.getGameProfile().getName() : "";
    }

    private final class PlayerRowView extends Row {
        final GuiSyncData data;
        final GuiSyncData.PlayerRow p;

        PlayerRowView(GuiSyncData data, GuiSyncData.PlayerRow p) {
            this.data = data;
            this.p = p;
        }

        @Override
        boolean hoverable() {
            return true;
        }

        @Override
        void build(int x, int y, int w) {
            if (!data.canAssignTeams) {
                return;
            }
            boolean lobby = "LOBBY".equals(data.matchState);
            boolean active = isActiveState(data.matchState);
            String[] teams = {"RUNNER", "HUNTER", "SPECTATOR"};
            int segW = 58;
            int sx = x + w - segW * 3 - 4;
            for (int i = 0; i < teams.length; i++) {
                final String team = teams[i];
                boolean current = team.equals(p.team);
                boolean allowed = !current && (lobby || (active && "HUNTER".equals(team) && "SPECTATOR".equals(p.team)));
                FlatButton b = new FlatButton(sx + i * (segW + 2), y + 2, segW, BTN_H, GuiText.teamLabel(team),
                        FlatButton.Style.SEGMENT,
                        btn -> ClientNetworking.sendGuiAction("TEAM_SET", p.name, team.toLowerCase(Locale.ROOT), ""))
                        .selected(current).accent(UiDraw.teamColor(team)).enabled(allowed);
                if (!current && !allowed && !lobby) {
                    b.tooltip(GuiText.tr("top-manhunt.gui.teams.locked_tooltip"));
                }
                addButton(b);
            }
        }

        @Override
        void draw(MatrixStack m, int x, int y, int w, boolean hovered) {
            boolean self = p.name.equals(selfName());
            String suffix;
            int suffixColor = UiDraw.DIM;
            if (p.eliminated) {
                suffix = GuiText.tr("top-manhunt.gui.player.eliminated");
                suffixColor = UiDraw.HUNTER;
            } else if (!p.online) {
                suffix = GuiText.tr("top-manhunt.gui.player.offline");
            } else if (self) {
                suffix = GuiText.tr("top-manhunt.gui.player.you");
            } else {
                suffix = "";
            }
            drawPlayerIdentity(m, p.name, x, y, !p.online || p.eliminated,
                    p.eliminated ? UiDraw.DIM : (self ? UiDraw.ACCENT : UiDraw.TEXT), suffix, suffixColor);
            if ("RUNNER".equals(p.team) && p.lives >= 0 && !p.eliminated) {
                int lx = x + 21 + textRenderer.getWidth(p.name) + 6 + (suffix.isEmpty() ? 0 : textRenderer.getWidth(suffix) + 8);
                UiDraw.heart(m, lx, y + 5, true);
                textRenderer.drawWithShadow(m, "×" + p.lives, lx + 10, y + 6, UiDraw.TEXT);
            }
        }
    }

    private final class RequestRowView extends Row {
        final GuiSyncData data;
        final GuiSyncData.TeamRequestRow r;

        RequestRowView(GuiSyncData data, GuiSyncData.TeamRequestRow r) {
            this.data = data;
            this.r = r;
        }

        @Override
        boolean hoverable() {
            return true;
        }

        @Override
        void build(int x, int y, int w) {
            if (data.canAssignTeams) {
                String accept = GuiText.tr("top-manhunt.gui.teams.accept");
                int bw = textRenderer.getWidth(accept) + 18;
                addButton(new FlatButton(x + w - bw - 4, y + 2, bw, BTN_H, accept, FlatButton.Style.PRIMARY,
                        b -> ClientNetworking.sendGuiAction("TEAM_ACCEPT", r.playerName, "", ""))
                        .enabled("LOBBY".equals(data.matchState)));
            }
        }

        @Override
        void draw(MatrixStack m, int x, int y, int w, boolean hovered) {
            String wants = GuiText.tr("top-manhunt.gui.teams.wants_to_join");
            drawPlayerIdentity(m, r.playerName, x, y, false, UiDraw.TEXT, wants, UiDraw.MUTED);
            int tx = x + 21 + textRenderer.getWidth(r.playerName) + 6 + textRenderer.getWidth(wants) + 4;
            textRenderer.drawWithShadow(m, GuiText.teamLabel(r.requestedTeam), tx, y + 6, UiDraw.teamColor(r.requestedTeam));
        }
    }

    private final class SettingRow extends Row {
        final GuiSyncData data;
        final String key;
        final SettingsRegistry.SettingEntry entry;
        final String raw;
        final boolean editable;

        SettingRow(GuiSyncData data, String key) {
            this.data = data;
            this.key = key;
            this.entry = SettingsRegistry.getEntry(key);
            this.raw = data.settings.containsKey(key) ? data.settings.get(key) : "";
            this.editable = data.settingsEditable && data.canChangeSettings
                    && (entry == null || !entry.isMainHostOnly() || data.isMainHost);
        }

        @Override
        boolean hoverable() {
            return true;
        }

        @Override
        void build(int x, int y, int w) {
            if (entry == null) {
                return;
            }
            int cx = x + w - CTRL_W - 4;
            int by = y + 2;
            boolean editingThis = key.equals(editingKey) && editable;

            switch (entry.getType()) {
                case BOOLEAN: {
                    boolean on = "true".equalsIgnoreCase(raw);
                    int half = (CTRL_W - 2) / 2;
                    addButton(new FlatButton(cx, by, half, BTN_H, GuiText.onOff(true), FlatButton.Style.SEGMENT,
                            b -> ClientNetworking.sendGuiAction("SET_SETTING", key, "true", ""))
                            .selected(on).accent(UiDraw.OK).enabled(editable && !on));
                    addButton(new FlatButton(cx + half + 2, by, half, BTN_H, GuiText.onOff(false), FlatButton.Style.SEGMENT,
                            b -> ClientNetworking.sendGuiAction("SET_SETTING", key, "false", ""))
                            .selected(!on).accent(UiDraw.MUTED).enabled(editable && on));
                    break;
                }
                case ENUM: {
                    List<String> options = entry.getSuggestions();
                    if (!buildEnumSegments(options, cx, by)) {
                        if (editable) {
                            addButton(new FlatButton(cx, by, CTRL_W, BTN_H, GuiText.enumLabel(raw) + "  ▸",
                                    FlatButton.Style.NORMAL, b -> cycleEnum(options, Screen.hasShiftDown() ? -1 : 1))
                                    .tooltip(GuiText.tr("top-manhunt.gui.tooltip.cycle")));
                        }
                    }
                    break;
                }
                case OVERRIDES_MAP: {
                    if (editingThis) {
                        int fx = x + 4;
                        int fw = w - 8 - 2 * 46 - 4;
                        makeField(fx, by, fw, 128, draftText, GuiText.tr("top-manhunt.gui.overrides_hint"), true);
                        addEditButtons(fx + fw + 4, by);
                    } else if (editable) {
                        addButton(new FlatButton(cx, by, CTRL_W, BTN_H, GuiText.tr("top-manhunt.gui.edit"),
                                FlatButton.Style.NORMAL, b -> startEditing(key, GuiText.overridesForEditing(raw))));
                    }
                    break;
                }
                case INTEGER:
                case FLOAT:
                default: {
                    if (editingThis) {
                        int fw = CTRL_W - 2 * 30 - 4;
                        int fx = x + w - 4 - 60 - 4 - fw;
                        makeField(fx, by, fw, 16, draftText, "", true);
                        addEditButtons(fx + fw + 4, by, 30);
                    } else if (editable) {
                        addButton(new FlatButton(cx, by, 18, BTN_H, "-", FlatButton.Style.NORMAL, b -> step(-1)));
                        addButton(new FlatButton(cx + 20, by, CTRL_W - 40, BTN_H, GuiText.formatValue(key, raw),
                                FlatButton.Style.NORMAL, b -> startEditing(key, raw))
                                .tooltip(GuiText.tr("top-manhunt.gui.tooltip.click_to_type")));
                        addButton(new FlatButton(cx + CTRL_W - 18, by, 18, BTN_H, "+", FlatButton.Style.NORMAL, b -> step(1)));
                    }
                    break;
                }
            }
        }

        private void addEditButtons(int x, int y) {
            addEditButtons(x, y, 46);
        }

        private void addEditButtons(int x, int y, int bw) {
            addButton(new FlatButton(x, y, bw, BTN_H, GuiText.tr("top-manhunt.gui.apply"), FlatButton.Style.PRIMARY,
                    b -> applyEdit()));
            addButton(new FlatButton(x + bw + 2, y, bw, BTN_H, GuiText.tr("top-manhunt.gui.cancel"), FlatButton.Style.NORMAL,
                    b -> cancelEdit()));
        }

        /** Segmented buttons when every option label fits; returns false to fall back to a cycle button. */
        private boolean buildEnumSegments(List<String> options, int cx, int by) {
            if (options.isEmpty() || options.size() > 4) {
                return false;
            }
            List<String> labels = new ArrayList<String>();
            int total = 0;
            for (String o : options) {
                String shortKey = "top-manhunt.enum." + o.toLowerCase(Locale.ROOT) + ".short";
                String label = GuiText.has(shortKey) ? GuiText.tr(shortKey) : GuiText.enumLabel(o);
                labels.add(label);
                total += textRenderer.getWidth(label) + 8;
            }
            int gaps = (options.size() - 1) * 2;
            if (total + gaps > CTRL_W) {
                return false;
            }
            int extra = (CTRL_W - gaps - total) / options.size();
            int sx = cx;
            for (int i = 0; i < options.size(); i++) {
                final String opt = options.get(i);
                int sw = textRenderer.getWidth(labels.get(i)) + 8 + extra;
                if (i == options.size() - 1) {
                    sw = cx + CTRL_W - sx;
                }
                boolean sel = opt.equalsIgnoreCase(raw);
                addButton(new FlatButton(sx, by, sw, BTN_H, labels.get(i), FlatButton.Style.SEGMENT,
                        b -> ClientNetworking.sendGuiAction("SET_SETTING", key, opt, ""))
                        .selected(sel).accent(UiDraw.ACCENT).enabled(editable && !sel)
                        .tooltip(GuiText.enumLabel(opt)));
                sx += sw + 2;
            }
            return true;
        }

        private void cycleEnum(List<String> options, int dir) {
            if (options.isEmpty()) {
                return;
            }
            int pos = 0;
            for (int i = 0; i < options.size(); i++) {
                if (options.get(i).equalsIgnoreCase(raw)) {
                    pos = i;
                }
            }
            String next = options.get(((pos + dir) % options.size() + options.size()) % options.size());
            ClientNetworking.sendGuiAction("SET_SETTING", key, next, "");
        }

        private void step(int dir) {
            int mult = Screen.hasShiftDown() ? 10 : 1;
            double min = entry.getMin();
            double max = entry.getMax();
            if (entry.getType() == SettingsRegistry.SettingType.FLOAT) {
                try {
                    double v = Double.parseDouble(raw) + dir * 0.5 * mult;
                    v = clampRange(Math.round(v * 10.0) / 10.0, min, max);
                    ClientNetworking.sendGuiAction("SET_SETTING", key, String.format(Locale.ROOT, "%.1f", Double.valueOf(v)), "");
                } catch (NumberFormatException ignored) {
                }
                return;
            }
            try {
                long v = Long.parseLong(raw.trim()) + (long) dir * stepFor(key) * mult;
                v = (long) clampRange(v, min, max);
                ClientNetworking.sendGuiAction("SET_SETTING", key, Long.toString(v), "");
            } catch (NumberFormatException ignored) {
            }
        }

        @Override
        void draw(MatrixStack m, int x, int y, int w, boolean hovered) {
            boolean editingThis = key.equals(editingKey) && editable;
            if (editingThis && entry != null && entry.getType() == SettingsRegistry.SettingType.OVERRIDES_MAP) {
                return; // the field spans the row
            }
            int labelMax = w - CTRL_W - 20;
            String label = GuiText.settingLabel(key);
            textRenderer.drawWithShadow(m, textRenderer.trimToWidth(label, labelMax), x + 6, y + 6, UiDraw.TEXT);
            if (entry != null && entry.isMainHostOnly()) {
                int lw = Math.min(labelMax, textRenderer.getWidth(label));
                String tag = GuiText.tr("top-manhunt.gui.tag.main_host");
                int tx = x + 6 + lw + 6;
                int tw = textRenderer.getWidth(tag);
                if (tx + tw + 6 < x + w - CTRL_W - 8) {
                    UiDraw.panel(m, tx - 3, y + 4, tx + tw + 3, y + 16, 0x33FFC94D, 0x66FFC94D);
                    textRenderer.drawWithShadow(m, tag, tx, y + 6, UiDraw.ACCENT);
                }
            }
            if (entry == null) {
                return;
            }
            // Read-only values (no widget) are drawn as text, right-aligned in the control column.
            boolean hasWidget = editable
                    || entry.getType() == SettingsRegistry.SettingType.BOOLEAN
                    || (entry.getType() == SettingsRegistry.SettingType.ENUM && enumFitsSegments());
            if (!hasWidget) {
                String val = textRenderer.trimToWidth(GuiText.formatValue(key, raw), CTRL_W);
                textRenderer.drawWithShadow(m, val, x + w - 4 - textRenderer.getWidth(val), y + 6, UiDraw.MUTED);
            } else if (editable && entry.getType() == SettingsRegistry.SettingType.OVERRIDES_MAP && !editingThis) {
                String val = textRenderer.trimToWidth(GuiText.formatValue(key, raw), Math.max(0, w - CTRL_W - 30 - textRenderer.getWidth(label)));
                textRenderer.drawWithShadow(m, val, x + w - CTRL_W - 10 - textRenderer.getWidth(val), y + 6, UiDraw.MUTED);
            }
        }

        private boolean enumFitsSegments() {
            List<String> options = entry.getSuggestions();
            if (options.isEmpty() || options.size() > 4) {
                return false;
            }
            int total = 0;
            for (String o : options) {
                String shortKey = "top-manhunt.enum." + o.toLowerCase(Locale.ROOT) + ".short";
                total += textRenderer.getWidth(GuiText.has(shortKey) ? GuiText.tr(shortKey) : GuiText.enumLabel(o)) + 8;
            }
            return total + (options.size() - 1) * 2 <= CTRL_W;
        }

        @Override
        List<StringRenderable> tooltip() {
            List<StringRenderable> lines = new ArrayList<StringRenderable>();
            lines.add(new LiteralText(GuiText.settingLabel(key)).formatted(Formatting.WHITE));
            String desc = GuiText.settingDescription(key);
            if (!desc.isEmpty()) {
                lines.addAll(textRenderer.wrapLines(new LiteralText(desc).formatted(Formatting.GRAY), 220));
            }
            String range = GuiText.rangeHint(key);
            if (!range.isEmpty()) {
                lines.add(new LiteralText(range).formatted(Formatting.DARK_GRAY));
            }
            if (entry != null && entry.isMainHostOnly()) {
                lines.add(new LiteralText(GuiText.tr("top-manhunt.gui.tooltip.main_host_only")).formatted(Formatting.GOLD));
            }
            if (entry != null && (entry.getType() == SettingsRegistry.SettingType.INTEGER
                    || entry.getType() == SettingsRegistry.SettingType.FLOAT) && editable) {
                lines.add(new LiteralText(GuiText.tr("top-manhunt.gui.tooltip.shift_step")).formatted(Formatting.DARK_GRAY));
            }
            lines.add(new LiteralText(GuiText.tr("top-manhunt.gui.tooltip.key", key)).formatted(Formatting.DARK_GRAY));
            return lines;
        }
    }

    private static double clampRange(double v, double min, double max) {
        if (!Double.isNaN(min)) {
            v = Math.max(min, v);
        }
        if (!Double.isNaN(max)) {
            v = Math.min(max, v);
        }
        return v;
    }

    private static int stepFor(String key) {
        if ("center.x".equals(key) || "center.z".equals(key)) {
            return 100;
        }
        if (key.startsWith("center.random") || "border.size".equals(key)) {
            return 500;
        }
        if ("border.nether.customSize".equals(key)) {
            return 50;
        }
        if ("border.strongholdMargin".equals(key) || "start.headStartSeconds".equals(key)
                || "timeLimit.minutes".equals(key) || "compass.updateIntervalTicks".equals(key)) {
            return 5;
        }
        return 1;
    }

    private void startEditing(String key, String initial) {
        editingKey = key;
        draftText = initial == null ? "" : initial;
        rebuild();
        if (inputField != null) {
            setFocused(inputField);
            inputField.setSelected(true);
        }
    }

    private void applyEdit() {
        if (editingKey == null || inputField == null) {
            return;
        }
        String key = editingKey;
        String text = inputField.getText().trim();
        editingKey = null;
        draftText = "";
        SettingsRegistry.SettingEntry entry = SettingsRegistry.getEntry(key);
        if (entry != null && entry.getType() == SettingsRegistry.SettingType.OVERRIDES_MAP && text.isEmpty()) {
            text = "clear";
        }
        ClientNetworking.sendGuiAction("SET_SETTING", key, text, "");
        rebuild();
    }

    private void cancelEdit() {
        editingKey = null;
        draftText = "";
        rebuild();
    }

    private final class PresetRowView extends Row {
        final GuiSyncData data;
        final String name;

        PresetRowView(GuiSyncData data, String name) {
            this.data = data;
            this.name = name;
        }

        @Override
        boolean hoverable() {
            return true;
        }

        @Override
        void build(int x, int y, int w) {
            if (!data.canChangeSettings) {
                return;
            }
            final String armKey = "delete:" + name;
            boolean armed = confirmArmed(armKey);
            String del = GuiText.tr(armed ? "top-manhunt.gui.confirm" : "top-manhunt.gui.presets.delete");
            String load = GuiText.tr("top-manhunt.gui.presets.load");
            int dw = Math.max(textRenderer.getWidth(GuiText.tr("top-manhunt.gui.presets.delete")),
                    textRenderer.getWidth(GuiText.tr("top-manhunt.gui.confirm"))) + 16;
            int lw = textRenderer.getWidth(load) + 18;
            addButton(new FlatButton(x + w - dw - 4, y + 2, dw, BTN_H, del,
                    armed ? FlatButton.Style.DANGER : FlatButton.Style.GHOST, b -> {
                if (confirmOrArm(armKey)) {
                    ClientNetworking.sendGuiAction("PRESET_DELETE", name, "", "");
                }
            }).textColor(UiDraw.HUNTER));
            FlatButton loadBtn = new FlatButton(x + w - dw - lw - 8, y + 2, lw, BTN_H, load, FlatButton.Style.NORMAL,
                    b -> ClientNetworking.sendGuiAction("PRESET_LOAD", name, "", ""));
            loadBtn.enabled(data.settingsEditable);
            if (!data.settingsEditable) {
                loadBtn.tooltip(GuiText.tr("top-manhunt.gui.locked_short"));
            }
            addButton(loadBtn);
        }

        @Override
        void draw(MatrixStack m, int x, int y, int w, boolean hovered) {
            UiDraw.roundRect(m, x + 6, y + 6, x + 14, y + 14, UiDraw.withAlpha(UiDraw.ACCENT, 0.7f));
            textRenderer.drawWithShadow(m, textRenderer.trimToWidth(name, w - 150), x + 20, y + 6, UiDraw.TEXT);
        }
    }

    private final class CoHostRowView extends Row {
        final GuiSyncData data;
        final GuiSyncData.CoHostRow c;

        CoHostRowView(GuiSyncData data, GuiSyncData.CoHostRow c) {
            this.data = data;
            this.c = c;
        }

        @Override
        boolean hoverable() {
            return true;
        }

        @Override
        void build(int x, int y, int w) {
            String[] keys = {"changeSettings", "assignTeams", "startMatch", "pauseResume", "reset"};
            boolean[] vals = {c.changeSettings, c.assignTeams, c.startMatch, c.pauseResume, c.reset};
            int right = x + w - 4;
            if (data.isMainHost) {
                final String armKey = "remove:" + c.name;
                boolean armed = confirmArmed(armKey);
                String rem = GuiText.tr(armed ? "top-manhunt.gui.confirm" : "top-manhunt.gui.hosts.remove");
                int rw = Math.max(textRenderer.getWidth(GuiText.tr("top-manhunt.gui.hosts.remove")),
                        textRenderer.getWidth(GuiText.tr("top-manhunt.gui.confirm"))) + 14;
                addButton(new FlatButton(right - rw, y + 2, rw, BTN_H, rem,
                        armed ? FlatButton.Style.DANGER : FlatButton.Style.GHOST, b -> {
                    if (confirmOrArm(armKey)) {
                        ClientNetworking.sendGuiAction("COHOST_REMOVE", c.name, "", "");
                    }
                }).textColor(UiDraw.HUNTER));
                right -= rw + 6;
            }
            int total = 0;
            int[] widths = new int[keys.length];
            for (int i = 0; i < keys.length; i++) {
                widths[i] = textRenderer.getWidth(GuiText.permissionLabel(keys[i])) + 10;
                total += widths[i] + 2;
            }
            int sx = right - total + 2;
            for (int i = 0; i < keys.length; i++) {
                final String perm = keys[i];
                final boolean cur = vals[i];
                addButton(new FlatButton(sx, y + 2, widths[i], BTN_H, GuiText.permissionLabel(perm), FlatButton.Style.SEGMENT,
                        b -> ClientNetworking.sendGuiAction("COHOST_PERM", c.name, perm, cur ? "false" : "true"))
                        .selected(cur).accent(UiDraw.INFO).enabled(data.isMainHost)
                        .tooltip(GuiText.tr("top-manhunt.gui.hosts.perm_tooltip." + perm),
                                GuiText.tr(cur ? "top-manhunt.gui.hosts.granted" : "top-manhunt.gui.hosts.not_granted")));
                sx += widths[i] + 2;
            }
        }

        @Override
        void draw(MatrixStack m, int x, int y, int w, boolean hovered) {
            boolean self = c.name.equals(selfName());
            drawPlayerIdentity(m, c.name, x, y, false, self ? UiDraw.ACCENT : UiDraw.TEXT,
                    self ? GuiText.tr("top-manhunt.gui.player.you") : "", UiDraw.DIM);
        }
    }

    private final class MainHostRow extends Row {
        final String name;

        MainHostRow(String name) {
            this.name = name;
        }

        @Override
        void draw(MatrixStack m, int x, int y, int w, boolean hovered) {
            boolean self = name.equals(selfName());
            drawPlayerIdentity(m, name, x, y, false, UiDraw.ACCENT,
                    self ? GuiText.tr("top-manhunt.gui.player.you") : "", UiDraw.DIM);
        }
    }

    private void buildRows(GuiSyncData data) {
        rows.clear();
        switch (activeTab) {
            case TEAMS:
                buildTeamRows(data);
                break;
            case RULES:
                buildSettingRows(data, SettingsLayout.Page.RULES);
                break;
            case TRACKING:
                buildSettingRows(data, SettingsLayout.Page.TRACKING);
                break;
            case WORLD:
                buildSettingRows(data, SettingsLayout.Page.WORLD);
                break;
            case PRESETS:
                rows.add(new HeaderRow(GuiText.tr("top-manhunt.gui.presets.header"), Integer.toString(data.presets.size()), UiDraw.ACCENT));
                if (data.presets.isEmpty()) {
                    rows.add(new TextRow(GuiText.tr(data.canChangeSettings
                            ? "top-manhunt.gui.presets.empty" : "top-manhunt.gui.presets.empty_viewer"), UiDraw.DIM));
                }
                for (String p : data.presets) {
                    rows.add(new PresetRowView(data, p));
                }
                break;
            case HOSTS:
                rows.add(new HeaderRow(GuiText.tr("top-manhunt.gui.hosts.main"), "", UiDraw.ACCENT));
                rows.add(new MainHostRow(data.mainHostName));
                rows.add(new HeaderRow(GuiText.tr("top-manhunt.gui.hosts.cohosts"), Integer.toString(data.coHosts.size()), UiDraw.INFO));
                if (data.coHosts.isEmpty()) {
                    rows.add(new TextRow(GuiText.tr(data.isMainHost
                            ? "top-manhunt.gui.hosts.empty" : "top-manhunt.gui.hosts.empty_viewer"), UiDraw.DIM));
                }
                for (GuiSyncData.CoHostRow c : data.coHosts) {
                    rows.add(new CoHostRowView(data, c));
                }
                break;
            default:
                break;
        }
    }

    private void buildTeamRows(GuiSyncData data) {
        if (!data.teamRequests.isEmpty()) {
            rows.add(new HeaderRow(GuiText.tr("top-manhunt.gui.teams.requests"), Integer.toString(data.teamRequests.size()), UiDraw.INFO));
            for (GuiSyncData.TeamRequestRow r : data.teamRequests) {
                rows.add(new RequestRowView(data, r));
            }
        }
        String[] order = {"RUNNER", "HUNTER", "SPECTATOR"};
        String[] headerKeys = {"top-manhunt.gui.teams.runners", "top-manhunt.gui.teams.hunters", "top-manhunt.gui.teams.spectators"};
        String[] emptyKeys = {"top-manhunt.gui.teams.empty_runners", "top-manhunt.gui.teams.empty_hunters", "top-manhunt.gui.teams.empty_spectators"};
        for (int t = 0; t < order.length; t++) {
            List<GuiSyncData.PlayerRow> members = new ArrayList<GuiSyncData.PlayerRow>();
            for (GuiSyncData.PlayerRow p : data.players) {
                if (order[t].equals(p.team)) {
                    members.add(p);
                }
            }
            rows.add(new HeaderRow(GuiText.tr(headerKeys[t]), Integer.toString(members.size()), UiDraw.teamColor(order[t])));
            if (members.isEmpty()) {
                rows.add(new TextRow(GuiText.tr(emptyKeys[t]), UiDraw.DIM));
            }
            for (GuiSyncData.PlayerRow p : members) {
                rows.add(new PlayerRowView(data, p));
            }
        }
    }

    private void buildSettingRows(GuiSyncData data, SettingsLayout.Page page) {
        for (SettingsLayout.Section section : SettingsLayout.getSections(page)) {
            List<String> keys = new ArrayList<String>();
            for (String key : section.getKeys()) {
                if (SettingsRegistry.hasKey(key) && SettingsLayout.isRelevant(key, data.settings)) {
                    keys.add(key);
                }
            }
            if (keys.isEmpty()) {
                continue;
            }
            rows.add(new HeaderRow(GuiText.tr("top-manhunt.gui.section." + section.getId()), "", UiDraw.ACCENT));
            for (String key : keys) {
                rows.add(new SettingRow(data, key));
            }
        }
        if (page == SettingsLayout.Page.RULES) {
            List<String> other = SettingsLayout.getUnplacedKeys();
            if (!other.isEmpty()) {
                rows.add(new HeaderRow(GuiText.tr("top-manhunt.gui.section.other"), "", UiDraw.ACCENT));
                for (String key : other) {
                    rows.add(new SettingRow(data, key));
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Input
    // ------------------------------------------------------------------

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        int next = scrollRow - (int) Math.signum(amount) * (Screen.hasShiftDown() ? 5 : 1);
        next = Math.max(0, Math.min(maxScroll, next));
        if (next != scrollRow) {
            scrollRow = next;
            refreshFromSync();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    private int[] scrollbarTrack() {
        int x2 = px + pw - 6;
        return new int[]{x2 - 3, listTop, x2, listTop + visibleRows * ROW_H};
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (maxScroll > 0 && button == 0) {
            int[] t = scrollbarTrack();
            if (mouseX >= t[0] - 3 && mouseX <= t[2] + 2 && mouseY >= t[1] && mouseY <= t[3]) {
                draggingScrollbar = true;
                dragScrollTo(mouseY);
                return true;
            }
        }
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        // Clicking outside an inline numeric editor cancels it.
        if (editingKey != null && inputField != null && !inputField.isMouseOver(mouseX, mouseY) && !handled) {
            cancelEdit();
        }
        return handled;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (draggingScrollbar) {
            dragScrollTo(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingScrollbar = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void dragScrollTo(double mouseY) {
        int[] t = scrollbarTrack();
        double frac = (mouseY - t[1]) / Math.max(1.0, t[3] - t[1]);
        int next = (int) Math.round(frac * maxScroll);
        next = Math.max(0, Math.min(maxScroll, next));
        if (next != scrollRow) {
            scrollRow = next;
            refreshFromSync();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.inputField != null && this.inputField.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                if (editingKey != null) {
                    applyEdit();
                } else {
                    submitToolbarInput();
                }
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                if (editingKey != null) {
                    cancelEdit();
                } else {
                    this.inputField.setSelected(false);
                    this.setFocused(null);
                }
                return true;
            }
            return this.inputField.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && editingKey != null) {
            cancelEdit();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------

    @Override
    public void render(MatrixStack m, int mouseX, int mouseY, float delta) {
        this.renderBackground(m);
        GuiSyncData data = ClientState.getGuiData();
        if (data != lastSeenData) {
            noteFeedback(data);
        }

        UiDraw.panel(m, px, top, px + pw, bottom, UiDraw.SCREEN_BG, UiDraw.SCREEN_BORDER);
        UiDraw.fill(m, px + 1, top + 1, px + pw - 1, top + 2, UiDraw.withAlpha(UiDraw.ACCENT, 0.85f));
        renderHeader(m, data);
        UiDraw.hLine(m, px + 8, px + pw - 8, tabsY + BTN_H, UiDraw.DIVIDER);

        if (data == null) {
            int phase = (int) ((System.currentTimeMillis() / 400L) % 3L);
            String dots = phase == 0 ? "." : (phase == 1 ? ".." : "...");
            String loading = GuiText.tr("top-manhunt.gui.loading") + dots;
            this.textRenderer.drawWithShadow(m, loading, this.width / 2.0f - this.textRenderer.getWidth(loading) / 2.0f,
                    this.height / 2.0f - 4, UiDraw.MUTED);
            super.render(m, mouseX, mouseY, delta);
            renderButtonTooltips(m, mouseX, mouseY);
            return;
        }

        renderToolbarDecor(m, data);

        // List rows
        int rowX = px + 8;
        int rowW = pw - 16 - 8;
        Row hoveredRow = null;
        for (int i = 0; i < visibleRows; i++) {
            int idx = scrollRow + i;
            if (idx >= rows.size()) {
                break;
            }
            Row row = rows.get(idx);
            int ry = listTop + i * ROW_H;
            boolean hovered = mouseX >= rowX && mouseX < rowX + rowW && mouseY >= ry && mouseY < ry + ROW_H;
            if (hovered && row.hoverable()) {
                UiDraw.roundRect(m, rowX, ry, rowX + rowW, ry + ROW_H, UiDraw.ROW_HOVER);
            }
            row.draw(m, rowX, ry, rowW, hovered);
            if (hovered && mouseX < rowX + rowW - CTRL_W - 8) {
                hoveredRow = row;
            }
        }
        renderScrollbar(m);

        for (int[] box : fieldBoxes) {
            boolean focused = inputField != null && inputField.isFocused();
            UiDraw.panel(m, box[0], box[1], box[2], box[3], 0xFF0B0D11, focused ? UiDraw.withAlpha(UiDraw.ACCENT, 0.8f) : 0xFF3A4150);
        }

        renderStatusLine(m, data);
        super.render(m, mouseX, mouseY, delta);

        if (!renderButtonTooltips(m, mouseX, mouseY) && hoveredRow != null) {
            List<StringRenderable> tip = hoveredRow.tooltip();
            if (tip != null && !tip.isEmpty()) {
                this.renderTooltip(m, tip, mouseX, mouseY);
            }
        }
    }

    private void renderHeader(MatrixStack m, GuiSyncData data) {
        int x = px + 10;
        int y = top + 10;
        String title = GuiText.tr("top-manhunt.gui.title");
        this.textRenderer.drawWithShadow(m, new LiteralText(title).formatted(Formatting.BOLD), x, y, UiDraw.TEXT);
        x += this.textRenderer.getWidth(new LiteralText(title).formatted(Formatting.BOLD)) + 8;
        if (data == null) {
            return;
        }

        // State chip
        String state = data.matchState;
        HudSyncData hud = ClientState.getHudData();
        String chip = GuiText.stateLabel(state);
        int chipColor = GuiText.stateColor(state);
        if ("ENDED".equals(state) && hud != null && !hud.winOutcome.isEmpty()) {
            chip = GuiText.outcomeLabel(hud.winOutcome);
            chipColor = GuiText.outcomeColor(hud.winOutcome);
        }
        if (hud != null && (isActiveState(state) || "ENDED".equals(state)) && hud.elapsedMatchTicks > 0) {
            chip = chip + "  " + GuiText.clock(hud.elapsedMatchTicks);
        }
        int cw = this.textRenderer.getWidth(chip) + 16;
        UiDraw.panel(m, x, y - 3, x + cw, y + 10, UiDraw.withAlpha(chipColor, 0.16f), UiDraw.withAlpha(chipColor, 0.55f));
        UiDraw.disc(m, x + 6.0f, y + 3.5f, 2.2f, chipColor, 12);
        this.textRenderer.drawWithShadow(m, chip, x + 11, y, chipColor);

        // Role chip (right)
        String role = GuiText.tr("MAIN_HOST".equals(data.role) ? "top-manhunt.role.main_host"
                : ("CO_HOST".equals(data.role) ? "top-manhunt.role.co_host" : "top-manhunt.role.viewer"));
        int roleColor = "MAIN_HOST".equals(data.role) ? UiDraw.ACCENT : ("CO_HOST".equals(data.role) ? UiDraw.INFO : UiDraw.MUTED);
        int rw = this.textRenderer.getWidth(role) + 12;
        int rx = px + pw - 10 - rw;
        UiDraw.panel(m, rx, y - 3, rx + rw, y + 10, UiDraw.withAlpha(roleColor, 0.12f), UiDraw.withAlpha(roleColor, 0.45f));
        this.textRenderer.drawWithShadow(m, role, rx + 6, y, roleColor);
    }

    private void renderToolbarDecor(MatrixStack m, GuiSyncData data) {
        if (!hasToolbar(data)) {
            return;
        }
        int x = px + 8;
        int y = toolbarY;
        if (activeTab == Tab.TEAMS) {
            if (data.canAssignTeams) {
                String label = GuiText.tr("top-manhunt.gui.teams.runner_count");
                this.textRenderer.drawWithShadow(m, label, x, y + 4, UiDraw.MUTED);
                int sx = x + this.textRenderer.getWidth(label) + 6;
                String n = Integer.toString(randomizeRunnerCount);
                this.textRenderer.drawWithShadow(m, n, sx + 28 - this.textRenderer.getWidth(n) / 2.0f, y + 4, UiDraw.TEXT);
            } else {
                this.textRenderer.drawWithShadow(m, GuiText.tr("top-manhunt.gui.teams.ask_prompt"), x, y + 4, UiDraw.MUTED);
            }
        } else if (activeTab == Tab.WORLD) {
            int color;
            if (data.strongholdBlocking) {
                color = UiDraw.DANGER;
            } else if ("OK".equals(data.strongholdStatus) || "RANDOM_DEFERRED".equals(data.strongholdStatus)) {
                color = UiDraw.OK;
            } else {
                color = UiDraw.WARN;
            }
            UiDraw.disc(m, x + 4.0f, y + 7.5f, 3.0f, color, 14);
            String text = strongholdSummary(data);
            this.textRenderer.drawWithShadow(m, this.textRenderer.trimToWidth(text, pw - 130), x + 12, y + 4, color);
        }
    }

    private static String strongholdSummary(GuiSyncData data) {
        String status = data.strongholdStatus;
        String dist = data.strongholdDistance >= 0 ? GuiText.grouped(data.strongholdDistance) : "?";
        String coords = data.strongholdCoordsVisible && data.strongholdFound && !"RANDOM_DEFERRED".equals(status)
                ? GuiText.tr("top-manhunt.gui.world.coords", Integer.toString(data.strongholdX), Integer.toString(data.strongholdZ))
                : "";
        String base;
        if ("RANDOM_DEFERRED".equals(status)) {
            base = GuiText.tr("top-manhunt.gui.world.stronghold.random");
        } else if ("WARNING_NO_STRONGHOLD_IN_WORLD".equals(status)) {
            base = GuiText.tr("top-manhunt.gui.world.stronghold.none");
        } else if ("WARNING_OUTSIDE_BORDER".equals(status)) {
            base = GuiText.tr("top-manhunt.gui.world.stronghold.outside", dist);
        } else if ("WARNING_TOO_FAR_OFF_BORDER".equals(status)) {
            base = GuiText.tr("top-manhunt.gui.world.stronghold.far", dist);
        } else {
            base = GuiText.tr("top-manhunt.gui.world.stronghold.ok", dist);
        }
        if (data.strongholdBlocking) {
            base = base + " — " + GuiText.tr("top-manhunt.gui.world.start_blocked");
        }
        return coords.isEmpty() ? base : base + " " + coords;
    }

    private void renderScrollbar(MatrixStack m) {
        if (maxScroll <= 0) {
            return;
        }
        int[] t = scrollbarTrack();
        UiDraw.roundRect(m, t[0], t[1], t[2], t[3], 0x22FFFFFF);
        int trackH = t[3] - t[1];
        int total = rows.size();
        int thumbH = Math.max(12, trackH * visibleRows / Math.max(1, total));
        int thumbY = t[1] + (int) Math.round((trackH - thumbH) * (scrollRow / (double) maxScroll));
        UiDraw.roundRect(m, t[0], thumbY, t[2], thumbY + thumbH, draggingScrollbar ? UiDraw.ACCENT : 0x88FFFFFF);
    }

    private void renderStatusLine(MatrixStack m, GuiSyncData data) {
        int x = px + 10;
        int y = footerY - 12;
        long now = System.currentTimeMillis();
        String text;
        int color;
        if (now < statusUntil && !statusText.isEmpty()) {
            float fade = Math.min(1.0f, (statusUntil - now) / 800.0f);
            text = statusText;
            color = UiDraw.withAlpha(statusError ? UiDraw.DANGER : UiDraw.OK, Math.max(0.15f, fade));
        } else if (editingKey != null) {
            text = GuiText.tr("top-manhunt.gui.hint.editing");
            color = UiDraw.MUTED;
        } else if (isEditingSettingsTab() && !data.settingsEditable) {
            text = GuiText.tr("top-manhunt.gui.hint.locked");
            color = UiDraw.WARN;
        } else if (isEditingSettingsTab() && !data.canChangeSettings) {
            text = GuiText.tr("top-manhunt.gui.hint.read_only");
            color = UiDraw.MUTED;
        } else if (isEditingSettingsTab()) {
            text = GuiText.tr("top-manhunt.gui.hint.hover");
            color = UiDraw.DIM;
        } else {
            return;
        }
        this.textRenderer.drawWithShadow(m, this.textRenderer.trimToWidth(text, pw - 20), x, y, color);
    }

    private boolean renderButtonTooltips(MatrixStack m, int mouseX, int mouseY) {
        for (Element e : this.children()) {
            if (e instanceof FlatButton) {
                FlatButton b = (FlatButton) e;
                if (b.isWithin(mouseX, mouseY) && !b.getTooltipLines().isEmpty()) {
                    this.renderTooltip(m, b.getTooltipLines(), mouseX, mouseY);
                    return true;
                }
            }
        }
        return false;
    }
}
