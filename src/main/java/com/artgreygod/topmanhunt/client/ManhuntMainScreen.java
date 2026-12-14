package com.artgreygod.topmanhunt.client;

import com.artgreygod.topmanhunt.config.SettingsRegistry;
import com.artgreygod.topmanhunt.net.GuiSyncData;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;
import net.minecraft.text.TranslatableText;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Environment(EnvType.CLIENT)
public class ManhuntMainScreen extends Screen {
    public enum Tab {
        TEAMS("Teams"),
        GAMEPLAY("Gameplay"),
        COMPASS_HUD("Compass/HUD"),
        WORLD("World"),
        PRESETS("Presets"),
        HOSTS("Hosts");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    private static final List<String> COMPASS_HUD_KEYS = Arrays.asList(
            "compass.giveOnRelease",
            "compass.updateMode",
            "compass.updateIntervalTicks",
            "compass.crossDimensionMode",
            "compass.bound",
            "compass.runnerTracker",
            "hud.allowTracker",
            "hud.allowDistance",
            "hud.allowDimension",
            "hud.allowLivesPanel",
            "hud.allowTeamList",
            "hud.allowTimer",
            "hud.hideRunnerLivesFromHunters"
    );

    private static final List<String> WORLD_KEYS = Arrays.asList(
            "center.mode",
            "center.x",
            "center.z",
            "center.randomMaxDistance",
            "center.randomMinDistance",
            "border.type",
            "border.size",
            "border.soft.graceSeconds",
            "border.soft.damageAmount",
            "border.soft.damageIntervalSeconds",
            "border.nether.mode",
            "border.nether.customSize",
            "border.allowStartWithoutStronghold",
            "border.strongholdMargin"
    );

    private static final Set<String> NON_GAMEPLAY_KEYS = new HashSet<String>();

    static {
        NON_GAMEPLAY_KEYS.addAll(COMPASS_HUD_KEYS);
        NON_GAMEPLAY_KEYS.addAll(WORLD_KEYS);
    }

    private static final int ROW_HEIGHT = 21;

    private Tab activeTab = Tab.TEAMS;
    private int scrollOffset = 0;
    private int maxScroll = 0;
    private int randomizeRunnerCount = 1;
    private String editingSettingKey = null;
    private String draftInputText = "";
    private TextFieldWidget inputField;
    private long resetConfirmExpiresMs = 0L;

    public ManhuntMainScreen() {
        super(new TranslatableText("top-manhunt.gui.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public void refreshFromSync() {
        if (this.inputField != null) {
            this.draftInputText = this.inputField.getText();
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
        if (this.resetConfirmExpiresMs > 0L && System.currentTimeMillis() > this.resetConfirmExpiresMs) {
            this.resetConfirmExpiresMs = 0L;
            refreshFromSync();
        }
    }

    @Override
    protected void init() {
        super.init();
        this.inputField = null;
        GuiSyncData data = ClientState.getGuiData();
        if (data == null) {
            ClientNetworking.sendRequestGuiSync(false);
        }

        int panelW = Math.min(540, this.width - 16);
        int leftX = (this.width - panelW) / 2;

        // Tab buttons
        Tab[] tabs = Tab.values();
        int tabGap = 2;
        int tabW = (panelW - tabGap * (tabs.length - 1)) / tabs.length;
        int tabY = 30;
        for (int i = 0; i < tabs.length; i++) {
            final Tab t = tabs[i];
            int tx = leftX + i * (tabW + tabGap);
            String label = (t == activeTab) ? ("[" + t.label + "]") : t.label;
            ButtonWidget tabBtn = new ButtonWidget(tx, tabY, tabW, 18, new LiteralText(label),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            if (activeTab != t) {
                                activeTab = t;
                                scrollOffset = 0;
                                editingSettingKey = null;
                                draftInputText = "";
                                init(client, width, height);
                            }
                        }
                    });
            tabBtn.active = (t != activeTab);
            this.addButton(tabBtn);
        }

        int bodyTop = 54;
        int bodyBottom = this.height - 52;
        int visibleRows = Math.max(1, (bodyBottom - bodyTop) / ROW_HEIGHT);

        if (data != null) {
            buildBodyWidgets(data, leftX, panelW - 18, bodyTop, visibleRows);
            buildInputActionBar(data, leftX, panelW, this.height - 48);
        }

        // Scroll up/down buttons on right edge of body
        int scrollX = leftX + panelW - 16;
        ButtonWidget upBtn = new ButtonWidget(scrollX, bodyTop, 16, 16, new LiteralText("^"),
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        if (scrollOffset > 0) {
                            scrollOffset--;
                            init(client, width, height);
                        }
                    }
                });
        upBtn.active = scrollOffset > 0;
        this.addButton(upBtn);

        ButtonWidget downBtn = new ButtonWidget(scrollX, Math.max(bodyTop + 18, bodyBottom - 16), 16, 16,
                new LiteralText("v"), new ButtonWidget.PressAction() {
            @Override
            public void onPress(ButtonWidget button) {
                if (scrollOffset < maxScroll) {
                    scrollOffset++;
                    init(client, width, height);
                }
            }
        });
        downBtn.active = scrollOffset < maxScroll;
        this.addButton(downBtn);

        buildFooterBar(data, leftX, panelW, this.height - 24);
    }

    private void buildBodyWidgets(GuiSyncData data, int leftX, int bodyW, int bodyTop, int visibleRows) {
        if (activeTab == Tab.TEAMS) {
            buildTeamsBody(data, leftX, bodyW, bodyTop, visibleRows);
        } else if (activeTab == Tab.GAMEPLAY) {
            buildSettingsBody(data, getGameplayKeys(), false, leftX, bodyW, bodyTop, visibleRows);
        } else if (activeTab == Tab.COMPASS_HUD) {
            buildSettingsBody(data, COMPASS_HUD_KEYS, false, leftX, bodyW, bodyTop, visibleRows);
        } else if (activeTab == Tab.WORLD) {
            buildSettingsBody(data, WORLD_KEYS, true, leftX, bodyW, bodyTop, visibleRows);
        } else if (activeTab == Tab.PRESETS) {
            buildPresetsBody(data, leftX, bodyW, bodyTop, visibleRows);
        } else if (activeTab == Tab.HOSTS) {
            buildHostsBody(data, leftX, bodyW, bodyTop, visibleRows);
        }
    }

    private void buildTeamsBody(final GuiSyncData data, int leftX, int bodyW, int bodyTop, int visibleRows) {
        final boolean isLobby = "LOBBY".equals(data.matchState);
        final boolean activeMatch = isActiveState(data.matchState);

        List<Object> items = new ArrayList<Object>();
        for (GuiSyncData.TeamRequestRow req : data.teamRequests) {
            items.add(req);
        }
        for (GuiSyncData.PlayerRow p : data.players) {
            items.add(p);
        }

        maxScroll = Math.max(0, items.size() - visibleRows);
        if (scrollOffset > maxScroll) {
            scrollOffset = maxScroll;
        }

        for (int i = 0; i < visibleRows; i++) {
            int idx = scrollOffset + i;
            if (idx >= items.size()) {
                break;
            }
            int rowY = bodyTop + i * ROW_HEIGHT;
            Object item = items.get(idx);
            if (item instanceof GuiSyncData.TeamRequestRow) {
                final GuiSyncData.TeamRequestRow req = (GuiSyncData.TeamRequestRow) item;
                ButtonWidget acceptBtn = new ButtonWidget(leftX + bodyW - 60, rowY, 56, 18,
                        new LiteralText("Accept"), new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        ClientNetworking.sendGuiAction("TEAM_ACCEPT", req.playerName, "", "");
                    }
                });
                acceptBtn.active = data.canAssignTeams && isLobby;
                this.addButton(acceptBtn);
            } else if (item instanceof GuiSyncData.PlayerRow) {
                final GuiSyncData.PlayerRow pr = (GuiSyncData.PlayerRow) item;
                int btnX = leftX + bodyW - 114;
                ButtonWidget rBtn = new ButtonWidget(btnX, rowY, 34, 18, new LiteralText("Run"),
                        new ButtonWidget.PressAction() {
                            @Override
                            public void onPress(ButtonWidget button) {
                                ClientNetworking.sendGuiAction("TEAM_SET", pr.name, "runner", "");
                            }
                        });
                rBtn.active = data.canAssignTeams && isLobby && !"RUNNER".equals(pr.team);

                ButtonWidget hBtn = new ButtonWidget(btnX + 36, rowY, 38, 18, new LiteralText("Hunt"),
                        new ButtonWidget.PressAction() {
                            @Override
                            public void onPress(ButtonWidget button) {
                                ClientNetworking.sendGuiAction("TEAM_SET", pr.name, "hunter", "");
                            }
                        });
                boolean canMakeHunter = data.canAssignTeams && !"HUNTER".equals(pr.team)
                        && (isLobby || (activeMatch && "SPECTATOR".equals(pr.team)));
                hBtn.active = canMakeHunter;

                ButtonWidget sBtn = new ButtonWidget(btnX + 76, rowY, 36, 18, new LiteralText("Spec"),
                        new ButtonWidget.PressAction() {
                            @Override
                            public void onPress(ButtonWidget button) {
                                ClientNetworking.sendGuiAction("TEAM_SET", pr.name, "spectator", "");
                            }
                        });
                sBtn.active = data.canAssignTeams && isLobby && !"SPECTATOR".equals(pr.team);

                this.addButton(rBtn);
                this.addButton(hBtn);
                this.addButton(sBtn);
            }
        }
    }

    private void buildSettingsBody(
            final GuiSyncData data,
            List<String> keys,
            boolean includeStrongholdRow,
            int leftX,
            int bodyW,
            int bodyTop,
            int visibleRows
    ) {
        List<String> items = new ArrayList<String>();
        if (includeStrongholdRow) {
            items.add("__STRONGHOLD_ROW__");
        }
        items.addAll(keys);

        maxScroll = Math.max(0, items.size() - visibleRows);
        if (scrollOffset > maxScroll) {
            scrollOffset = maxScroll;
        }

        for (int i = 0; i < visibleRows; i++) {
            int idx = scrollOffset + i;
            if (idx >= items.size()) {
                break;
            }
            int rowY = bodyTop + i * ROW_HEIGHT;
            final String key = items.get(idx);
            if ("__STRONGHOLD_ROW__".equals(key)) {
                ButtonWidget checkBtn = new ButtonWidget(leftX + bodyW - 104, rowY, 100, 18,
                        new LiteralText("Check Stronghold"), new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        ClientNetworking.sendGuiAction("BORDER_CHECK", "", "", "");
                    }
                });
                checkBtn.active = data.isMainHost || data.isCoHost;
                this.addButton(checkBtn);
                continue;
            }

            final SettingsRegistry.SettingEntry entry = SettingsRegistry.getEntry(key);
            if (entry == null) {
                continue;
            }
            final String curVal = data.settings.containsKey(key) ? data.settings.get(key) : "";
            final boolean editable = data.settingsEditable && data.canChangeSettings
                    && (!entry.isMainHostOnly() || data.isMainHost);

            if (entry.getType() == SettingsRegistry.SettingType.BOOLEAN) {
                boolean boolVal = "true".equalsIgnoreCase(curVal);
                ButtonWidget toggle = new ButtonWidget(leftX + bodyW - 76, rowY, 72, 18,
                        new LiteralText(boolVal ? "ON" : "OFF"), new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        ClientNetworking.sendGuiAction("SET_SETTING", key, boolVal ? "false" : "true", "");
                    }
                });
                toggle.active = editable;
                this.addButton(toggle);
            } else if (entry.getType() == SettingsRegistry.SettingType.ENUM) {
                ButtonWidget cycle = new ButtonWidget(leftX + bodyW - 124, rowY, 120, 18,
                        new LiteralText(curVal), new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        List<String> suggestions = entry.getSuggestions();
                        if (!suggestions.isEmpty()) {
                            int pos = suggestions.indexOf(curVal);
                            String next = suggestions.get((pos + 1) % suggestions.size());
                            ClientNetworking.sendGuiAction("SET_SETTING", key, next, "");
                        }
                    }
                });
                cycle.active = editable;
                this.addButton(cycle);
            } else if (entry.getType() == SettingsRegistry.SettingType.OVERRIDES_MAP) {
                ButtonWidget editBtn = new ButtonWidget(leftX + bodyW - 76, rowY, 72, 18,
                        new LiteralText("Edit"), new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        editingSettingKey = key;
                        draftInputText = "clear".equals(curVal) || "{}".equals(curVal) ? "" : curVal;
                        init(client, width, height);
                    }
                });
                editBtn.active = editable;
                this.addButton(editBtn);
            } else {
                // INTEGER or FLOAT: -, Edit, +
                int stepX = leftX + bodyW - 118;
                ButtonWidget minusBtn = new ButtonWidget(stepX, rowY, 20, 18, new LiteralText("-"),
                        new ButtonWidget.PressAction() {
                            @Override
                            public void onPress(ButtonWidget button) {
                                stepNumericSetting(key, curVal, entry.getType(), -1);
                            }
                        });
                ButtonWidget editBtn = new ButtonWidget(stepX + 22, rowY, 70, 18, new LiteralText(curVal),
                        new ButtonWidget.PressAction() {
                            @Override
                            public void onPress(ButtonWidget button) {
                                editingSettingKey = key;
                                draftInputText = curVal;
                                init(client, width, height);
                            }
                        });
                ButtonWidget plusBtn = new ButtonWidget(stepX + 94, rowY, 20, 18, new LiteralText("+"),
                        new ButtonWidget.PressAction() {
                            @Override
                            public void onPress(ButtonWidget button) {
                                stepNumericSetting(key, curVal, entry.getType(), 1);
                            }
                        });
                minusBtn.active = editable;
                editBtn.active = editable;
                plusBtn.active = editable;
                this.addButton(minusBtn);
                this.addButton(editBtn);
                this.addButton(plusBtn);
            }
        }
    }

    private void buildPresetsBody(final GuiSyncData data, int leftX, int bodyW, int bodyTop, int visibleRows) {
        maxScroll = Math.max(0, data.presets.size() - visibleRows);
        if (scrollOffset > maxScroll) {
            scrollOffset = maxScroll;
        }
        for (int i = 0; i < visibleRows; i++) {
            int idx = scrollOffset + i;
            if (idx >= data.presets.size()) {
                break;
            }
            int rowY = bodyTop + i * ROW_HEIGHT;
            final String presetName = data.presets.get(idx);

            ButtonWidget loadBtn = new ButtonWidget(leftX + bodyW - 104, rowY, 48, 18,
                    new LiteralText("Load"), new ButtonWidget.PressAction() {
                @Override
                public void onPress(ButtonWidget button) {
                    ClientNetworking.sendGuiAction("PRESET_LOAD", presetName, "", "");
                }
            });
            loadBtn.active = data.canChangeSettings && data.settingsEditable;

            ButtonWidget delBtn = new ButtonWidget(leftX + bodyW - 52, rowY, 48, 18,
                    new LiteralText("Delete"), new ButtonWidget.PressAction() {
                @Override
                public void onPress(ButtonWidget button) {
                    ClientNetworking.sendGuiAction("PRESET_DELETE", presetName, "", "");
                }
            });
            delBtn.active = data.canChangeSettings;

            this.addButton(loadBtn);
            this.addButton(delBtn);
        }
    }

    private void buildHostsBody(final GuiSyncData data, int leftX, int bodyW, int bodyTop, int visibleRows) {
        // First item is Main Host info row, rest are CoHostRows
        int totalRows = 1 + data.coHosts.size();
        maxScroll = Math.max(0, totalRows - visibleRows);
        if (scrollOffset > maxScroll) {
            scrollOffset = maxScroll;
        }
        for (int i = 0; i < visibleRows; i++) {
            int idx = scrollOffset + i;
            if (idx >= totalRows) {
                break;
            }
            if (idx == 0) {
                continue; // Main Host header rendered in paint
            }
            int rowY = bodyTop + i * ROW_HEIGHT;
            final GuiSyncData.CoHostRow ch = data.coHosts.get(idx - 1);
            int rightX = leftX + bodyW - 208;
            addCoHostPermBtn(rightX, rowY, 32, "Set", ch.name, "changeSettings", ch.changeSettings, data.isMainHost);
            addCoHostPermBtn(rightX + 34, rowY, 34, "Team", ch.name, "assignTeams", ch.assignTeams, data.isMainHost);
            addCoHostPermBtn(rightX + 70, rowY, 36, "Start", ch.name, "startMatch", ch.startMatch, data.isMainHost);
            addCoHostPermBtn(rightX + 108, rowY, 36, "Pause", ch.name, "pauseResume", ch.pauseResume, data.isMainHost);
            addCoHostPermBtn(rightX + 146, rowY, 36, "Reset", ch.name, "reset", ch.reset, data.isMainHost);
            ButtonWidget remBtn = new ButtonWidget(rightX + 184, rowY, 22, 18, new LiteralText("X"),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            ClientNetworking.sendGuiAction("COHOST_REMOVE", ch.name, "", "");
                        }
                    });
            remBtn.active = data.isMainHost;
            this.addButton(remBtn);
        }
    }

    private void addCoHostPermBtn(
            int x,
            int y,
            int w,
            String shortLabel,
            final String playerName,
            final String permKey,
            final boolean current,
            boolean isMainHost
    ) {
        String prefix = current ? "+" : "-";
        ButtonWidget btn = new ButtonWidget(x, y, w, 18, new LiteralText(prefix + shortLabel),
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        ClientNetworking.sendGuiAction("COHOST_PERM", playerName, permKey, current ? "false" : "true");
                    }
                });
        btn.active = isMainHost;
        this.addButton(btn);
    }

    private void buildInputActionBar(final GuiSyncData data, int leftX, int panelW, int y) {
        boolean isLobby = "LOBBY".equals(data.matchState);
        if (activeTab == Tab.TEAMS) {
            ButtonWidget reqRun = new ButtonWidget(leftX, y, 88, 18, new LiteralText("Req Runner"),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            ClientNetworking.sendGuiAction("TEAM_REQUEST", "runner", "", "");
                        }
                    });
            reqRun.active = isLobby;
            ButtonWidget reqHunt = new ButtonWidget(leftX + 92, y, 88, 18, new LiteralText("Req Hunter"),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            ClientNetworking.sendGuiAction("TEAM_REQUEST", "hunter", "", "");
                        }
                    });
            reqHunt.active = isLobby;
            this.addButton(reqRun);
            this.addButton(reqHunt);

            int randX = leftX + panelW - 134;
            ButtonWidget decRand = new ButtonWidget(randX, y, 18, 18, new LiteralText("-"),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            if (randomizeRunnerCount > 1) {
                                randomizeRunnerCount--;
                                init(client, width, height);
                            }
                        }
                    });
            decRand.active = data.canAssignTeams && isLobby && randomizeRunnerCount > 1;
            ButtonWidget incRand = new ButtonWidget(randX + 20, y, 18, 18, new LiteralText("+"),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            randomizeRunnerCount++;
                            init(client, width, height);
                        }
                    });
            incRand.active = data.canAssignTeams && isLobby;
            ButtonWidget randBtn = new ButtonWidget(randX + 42, y, 92, 18,
                    new LiteralText("Randomize (" + randomizeRunnerCount + "R)"),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            ClientNetworking.sendGuiAction("TEAM_RANDOMIZE", Integer.toString(randomizeRunnerCount), "", "");
                        }
                    });
            randBtn.active = data.canAssignTeams && isLobby;
            this.addButton(decRand);
            this.addButton(incRand);
            this.addButton(randBtn);
        } else if ((activeTab == Tab.GAMEPLAY || activeTab == Tab.COMPASS_HUD || activeTab == Tab.WORLD)
                && editingSettingKey != null) {
            int fieldX = leftX + 125;
            int fieldW = Math.max(80, panelW - 225);
            this.inputField = new TextFieldWidget(this.textRenderer, fieldX, y, fieldW, 18, new LiteralText(""));
            this.inputField.setMaxLength(128);
            this.inputField.setText(draftInputText);
            this.inputField.setFocusUnlocked(true);
            this.addButton(this.inputField);
            this.setFocused(this.inputField);
            this.inputField.setSelected(true);

            ButtonWidget applyBtn = new ButtonWidget(fieldX + fieldW + 4, y, 48, 18, new LiteralText("Apply"),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            submitActiveInput();
                        }
                    });
            ButtonWidget cancelBtn = new ButtonWidget(fieldX + fieldW + 54, y, 42, 18, new LiteralText("Cancel"),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            editingSettingKey = null;
                            draftInputText = "";
                            init(client, width, height);
                        }
                    });
            this.addButton(applyBtn);
            this.addButton(cancelBtn);
        } else if (activeTab == Tab.PRESETS) {
            int fieldW = Math.max(100, panelW - 102);
            this.inputField = new TextFieldWidget(this.textRenderer, leftX, y, fieldW, 18, new LiteralText(""));
            this.inputField.setMaxLength(64);
            this.inputField.setText(draftInputText);
            this.inputField.setSuggestion("preset_name");
            this.inputField.setEditable(data.canChangeSettings);
            this.addButton(this.inputField);

            ButtonWidget saveBtn = new ButtonWidget(leftX + fieldW + 4, y, 96, 18, new LiteralText("Save Preset"),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            submitActiveInput();
                        }
                    });
            saveBtn.active = data.canChangeSettings;
            this.addButton(saveBtn);
        } else if (activeTab == Tab.HOSTS) {
            int fieldW = Math.max(90, panelW - 178);
            this.inputField = new TextFieldWidget(this.textRenderer, leftX, y, fieldW, 18, new LiteralText(""));
            this.inputField.setMaxLength(32);
            this.inputField.setText(draftInputText);
            this.inputField.setSuggestion("player_name");
            this.inputField.setEditable(data.isMainHost);
            this.addButton(this.inputField);

            ButtonWidget addBtn = new ButtonWidget(leftX + fieldW + 4, y, 84, 18, new LiteralText("Add Co-Host"),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            if (inputField != null && !inputField.getText().trim().isEmpty()) {
                                String target = inputField.getText().trim();
                                draftInputText = "";
                                ClientNetworking.sendGuiAction("COHOST_ADD", target, "", "");
                            }
                        }
                    });
            addBtn.active = data.isMainHost;

            ButtonWidget transferBtn = new ButtonWidget(leftX + fieldW + 90, y, 84, 18, new LiteralText("Make Main"),
                    new ButtonWidget.PressAction() {
                        @Override
                        public void onPress(ButtonWidget button) {
                            if (inputField != null && !inputField.getText().trim().isEmpty()) {
                                String target = inputField.getText().trim();
                                draftInputText = "";
                                ClientNetworking.sendGuiAction("HOST_TRANSFER", target, "", "");
                            }
                        }
                    });
            transferBtn.active = data.isMainHost;
            this.addButton(addBtn);
            this.addButton(transferBtn);
        }
    }

    private void buildFooterBar(final GuiSyncData data, int leftX, int panelW, int y) {
        String state = data == null ? "LOBBY" : data.matchState;
        boolean isLobby = "LOBBY".equals(state);
        boolean isPaused = "PAUSED".equals(state);
        final boolean activeMatch = isActiveState(state);

        ButtonWidget startBtn = new ButtonWidget(leftX, y, 48, 18, new LiteralText("Start"),
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        ClientNetworking.sendGuiAction("START", "", "", "");
                    }
                });
        startBtn.active = data != null && isLobby && data.canStartMatch;

        ButtonWidget pauseResumeBtn = new ButtonWidget(leftX + 51, y, 56, 18,
                new LiteralText(isPaused ? "Resume" : "Pause"), new ButtonWidget.PressAction() {
            @Override
            public void onPress(ButtonWidget button) {
                ClientNetworking.sendGuiAction(isPaused ? "RESUME" : "PAUSE", "", "", "");
            }
        });
        pauseResumeBtn.active = data != null && data.canPauseResume
                && (isPaused || "COUNTDOWN".equals(state) || "HEAD_START".equals(state) || "RUNNING".equals(state));

        ButtonWidget endBtn = new ButtonWidget(leftX + 110, y, 42, 18, new LiteralText("End"),
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        ClientNetworking.sendGuiAction("END", "", "", "");
                    }
                });
        endBtn.active = data != null && activeMatch && data.canEndMatch;

        boolean confirmArmed = resetConfirmExpiresMs > 0L && System.currentTimeMillis() <= resetConfirmExpiresMs;
        ButtonWidget resetBtn = new ButtonWidget(leftX + 155, y, 64, 18,
                new LiteralText(confirmArmed ? "Confirm?" : "Reset"), new ButtonWidget.PressAction() {
            @Override
            public void onPress(ButtonWidget button) {
                if (activeMatch && !(resetConfirmExpiresMs > 0L && System.currentTimeMillis() <= resetConfirmExpiresMs)) {
                    resetConfirmExpiresMs = System.currentTimeMillis() + 5000L;
                    init(client, width, height);
                    return;
                }
                resetConfirmExpiresMs = 0L;
                ClientNetworking.sendGuiAction("RESET", "", "", "");
            }
        });
        resetBtn.active = data != null && !isLobby && data.canReset;

        ButtonWidget hudOptBtn = new ButtonWidget(leftX + panelW - 126, y, 78, 18, new LiteralText("HUD Options"),
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        if (client != null) {
                            client.openScreen(new ClientOptionsScreen(ManhuntMainScreen.this));
                        }
                    }
                });

        ButtonWidget closeBtn = new ButtonWidget(leftX + panelW - 44, y, 44, 18, new LiteralText("Close"),
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        onClose();
                    }
                });

        this.addButton(startBtn);
        this.addButton(pauseResumeBtn);
        this.addButton(endBtn);
        this.addButton(resetBtn);
        this.addButton(hudOptBtn);
        this.addButton(closeBtn);
    }

    private void stepNumericSetting(
            String key,
            String curVal,
            SettingsRegistry.SettingType type,
            int direction
    ) {
        int multiplier = Screen.hasShiftDown() ? 10 : 1;
        if (type == SettingsRegistry.SettingType.FLOAT) {
            try {
                float f = Float.parseFloat(curVal);
                float next = Math.round((f + direction * 0.5f * multiplier) * 10.0f) / 10.0f;
                ClientNetworking.sendGuiAction("SET_SETTING", key, Float.toString(next), "");
            } catch (NumberFormatException ignored) {
            }
            return;
        }
        try {
            int val = Integer.parseInt(curVal);
            int baseStep = (key.startsWith("center.") || "border.size".equals(key) || "border.nether.customSize".equals(key))
                    ? 100
                    : 1;
            int next = val + direction * baseStep * multiplier;
            ClientNetworking.sendGuiAction("SET_SETTING", key, Integer.toString(next), "");
        } catch (NumberFormatException ignored) {
        }
    }

    private void submitActiveInput() {
        if (this.inputField == null) {
            return;
        }
        String text = this.inputField.getText().trim();
        if ((activeTab == Tab.GAMEPLAY || activeTab == Tab.COMPASS_HUD || activeTab == Tab.WORLD)
                && editingSettingKey != null) {
            String key = editingSettingKey;
            editingSettingKey = null;
            draftInputText = "";
            ClientNetworking.sendGuiAction("SET_SETTING", key, text, "");
        } else if (activeTab == Tab.PRESETS && !text.isEmpty()) {
            draftInputText = "";
            ClientNetworking.sendGuiAction("PRESET_SAVE", text, "", "");
        } else if (activeTab == Tab.HOSTS && !text.isEmpty()) {
            draftInputText = "";
            ClientNetworking.sendGuiAction("COHOST_ADD", text, "", "");
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (amount > 0 && scrollOffset > 0) {
            scrollOffset--;
            refreshFromSync();
            return true;
        }
        if (amount < 0 && scrollOffset < maxScroll) {
            scrollOffset++;
            refreshFromSync();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.inputField != null && this.inputField.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                submitActiveInput();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                this.inputField.setSelected(false);
                return true;
            }
            return this.inputField.keyPressed(keyCode, scanCode, modifiers);
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
        this.renderBackground(matrices);
        int panelW = Math.min(540, this.width - 16);
        int leftX = (this.width - panelW) / 2;

        DrawableHelper.fill(matrices, leftX - 4, 4, leftX + panelW + 4, this.height - 4, 0x880D0F14);
        GuiSyncData data = ClientState.getGuiData();

        if (data == null) {
            drawCenteredString(matrices, this.textRenderer, "Loading TOP Manhunt state from server...",
                    this.width / 2, this.height / 2 - 10, 0xFFE0E0E0);
            super.render(matrices, mouseX, mouseY, delta);
            return;
        }

        // Header
        String title = "TOP Manhunt v" + data.modVersion + " [" + data.matchState + "]";
        this.textRenderer.drawWithShadow(matrices, title, leftX, 8, 0xFFFFD54F);

        String roleText = "MAIN_HOST".equals(data.role) ? "Main Host"
                : ("CO_HOST".equals(data.role) ? "Co-Host" : "Viewer (Read-Only)");
        int roleColor = "MAIN_HOST".equals(data.role) ? 0xFF69F0AE
                : ("CO_HOST".equals(data.role) ? 0xFF40C4FF : 0xFFB0BEC5);
        int roleW = this.textRenderer.getWidth(roleText);
        this.textRenderer.drawWithShadow(matrices, roleText, leftX + panelW - roleW, 8, roleColor);

        String feedback = data.feedbackText;
        if (feedback == null || feedback.isEmpty()) {
            if (!data.settingsEditable && (activeTab == Tab.GAMEPLAY || activeTab == Tab.COMPASS_HUD || activeTab == Tab.WORLD)) {
                feedback = "Settings are locked after start. Use Reset to return to LOBBY.";
            } else if ("VIEWER".equals(data.role)) {
                feedback = "Read-only view (you can still request teams and customize local HUD Options).";
            }
        }
        if (feedback != null && !feedback.isEmpty()) {
            int fbColor = data.feedbackError ? 0xFFFF6E6E : 0xFFCFD8DC;
            String trimmedFb = this.textRenderer.trimToWidth(feedback, panelW);
            this.textRenderer.drawWithShadow(matrices, trimmedFb, leftX, 19, fbColor);
        }

        int bodyTop = 54;
        int bodyBottom = this.height - 52;
        int visibleRows = Math.max(1, (bodyBottom - bodyTop) / ROW_HEIGHT);
        DrawableHelper.fill(matrices, leftX - 2, bodyTop - 2, leftX + panelW - 18, bodyBottom + 2, 0x55161A22);

        renderBodyLabels(matrices, data, leftX, panelW - 18, bodyTop, visibleRows);

        if ((activeTab == Tab.GAMEPLAY || activeTab == Tab.COMPASS_HUD || activeTab == Tab.WORLD)
                && editingSettingKey != null) {
            String prompt = this.textRenderer.trimToWidth("Edit " + editingSettingKey + ":", 120);
            this.textRenderer.drawWithShadow(matrices, prompt, leftX, this.height - 43, 0xFFFFF59D);
        }

        super.render(matrices, mouseX, mouseY, delta);
    }

    private void renderBodyLabels(
            MatrixStack matrices,
            GuiSyncData data,
            int leftX,
            int bodyW,
            int bodyTop,
            int visibleRows
    ) {
        if (activeTab == Tab.TEAMS) {
            List<Object> items = new ArrayList<Object>();
            items.addAll(data.teamRequests);
            items.addAll(data.players);
            if (items.isEmpty()) {
                this.textRenderer.drawWithShadow(matrices, "No players tracked.", leftX + 4, bodyTop + 6, 0xFF9E9E9E);
                return;
            }
            for (int i = 0; i < visibleRows; i++) {
                int idx = scrollOffset + i;
                if (idx >= items.size()) {
                    break;
                }
                int textY = bodyTop + i * ROW_HEIGHT + 5;
                Object item = items.get(idx);
                if (item instanceof GuiSyncData.TeamRequestRow) {
                    GuiSyncData.TeamRequestRow req = (GuiSyncData.TeamRequestRow) item;
                    this.textRenderer.drawWithShadow(matrices,
                            "[Request] " + req.playerName + " -> " + req.requestedTeam,
                            leftX + 4, textY, 0xFF80D8FF);
                } else if (item instanceof GuiSyncData.PlayerRow) {
                    GuiSyncData.PlayerRow pr = (GuiSyncData.PlayerRow) item;
                    int color = "RUNNER".equals(pr.team) ? 0xFF69F0AE
                            : ("HUNTER".equals(pr.team) ? 0xFFFF8A80 : 0xFFB0BEC5);
                    StringBuilder sb = new StringBuilder();
                    sb.append(pr.name).append(" [").append(pr.team).append("]");
                    if (!pr.online) {
                        sb.append(" (offline)");
                    }
                    if (pr.eliminated) {
                        sb.append(" OUT");
                    } else if (pr.lives >= 0) {
                        sb.append(" ").append(pr.lives).append("L");
                    }
                    this.textRenderer.drawWithShadow(matrices,
                            this.textRenderer.trimToWidth(sb.toString(), bodyW - 122),
                            leftX + 4, textY, color);
                }
            }
            return;
        }

        if (activeTab == Tab.GAMEPLAY || activeTab == Tab.COMPASS_HUD || activeTab == Tab.WORLD) {
            List<String> keys = new ArrayList<String>();
            if (activeTab == Tab.WORLD) {
                keys.add("__STRONGHOLD_ROW__");
                keys.addAll(WORLD_KEYS);
            } else if (activeTab == Tab.COMPASS_HUD) {
                keys.addAll(COMPASS_HUD_KEYS);
            } else {
                keys.addAll(getGameplayKeys());
            }
            for (int i = 0; i < visibleRows; i++) {
                int idx = scrollOffset + i;
                if (idx >= keys.size()) {
                    break;
                }
                int textY = bodyTop + i * ROW_HEIGHT + 5;
                String key = keys.get(idx);
                if ("__STRONGHOLD_ROW__".equals(key)) {
                    String shText = formatStrongholdSummary(data);
                    int shColor = data.strongholdBlocking ? 0xFFFF5252
                            : ("OK".equals(data.strongholdStatus) || "RANDOM_DEFERRED".equals(data.strongholdStatus)
                            ? 0xFF69F0AE : 0xFFFFD54F);
                    this.textRenderer.drawWithShadow(matrices,
                            this.textRenderer.trimToWidth(shText, bodyW - 110),
                            leftX + 4, textY, shColor);
                } else {
                    SettingsRegistry.SettingEntry entry = SettingsRegistry.getEntry(key);
                    boolean mainOnly = entry != null && entry.isMainHostOnly();
                    String val = data.settings.containsKey(key) ? data.settings.get(key) : "";
                    String label = key + (mainOnly ? " *" : "");
                    int reserved = (entry != null && entry.getType() == SettingsRegistry.SettingType.OVERRIDES_MAP)
                            ? 145 : 130;
                    this.textRenderer.drawWithShadow(matrices,
                            this.textRenderer.trimToWidth(label, bodyW - reserved),
                            leftX + 4, textY, mainOnly ? 0xFFFFE082 : 0xFFE0E0E0);
                    if (entry != null && entry.getType() == SettingsRegistry.SettingType.OVERRIDES_MAP) {
                        this.textRenderer.drawWithShadow(matrices,
                                this.textRenderer.trimToWidth(val, 64),
                                leftX + bodyW - 144, textY, 0xFF80CBC4);
                    }
                }
            }
            return;
        }

        if (activeTab == Tab.PRESETS) {
            if (data.presets.isEmpty()) {
                this.textRenderer.drawWithShadow(matrices, "No saved presets yet. Enter a name below to save.",
                        leftX + 4, bodyTop + 6, 0xFF9E9E9E);
                return;
            }
            for (int i = 0; i < visibleRows; i++) {
                int idx = scrollOffset + i;
                if (idx >= data.presets.size()) {
                    break;
                }
                int textY = bodyTop + i * ROW_HEIGHT + 5;
                this.textRenderer.drawWithShadow(matrices,
                        this.textRenderer.trimToWidth(data.presets.get(idx), bodyW - 115),
                        leftX + 4, textY, 0xFFFFFFFF);
            }
            return;
        }

        if (activeTab == Tab.HOSTS) {
            int totalRows = 1 + data.coHosts.size();
            for (int i = 0; i < visibleRows; i++) {
                int idx = scrollOffset + i;
                if (idx >= totalRows) {
                    break;
                }
                int textY = bodyTop + i * ROW_HEIGHT + 5;
                if (idx == 0) {
                    this.textRenderer.drawWithShadow(matrices, "Main Host: " + data.mainHostName,
                            leftX + 4, textY, 0xFF69F0AE);
                } else {
                    GuiSyncData.CoHostRow ch = data.coHosts.get(idx - 1);
                    this.textRenderer.drawWithShadow(matrices,
                            this.textRenderer.trimToWidth(ch.name, bodyW - 216),
                            leftX + 4, textY, 0xFF80D8FF);
                }
            }
        }
    }

    private static String formatStrongholdSummary(GuiSyncData data) {
        if ("RANDOM_DEFERRED".equals(data.strongholdStatus)) {
            return "Stronghold: Random mode reachable";
        }
        if ("WARNING_NO_STRONGHOLD_IN_WORLD".equals(data.strongholdStatus)) {
            return "Stronghold: NONE FOUND (Start blocked!)";
        }
        String coords = data.strongholdCoordsVisible
                ? (" (" + data.strongholdX + ", " + data.strongholdZ + ")")
                : "";
        String dist = data.strongholdDistance >= 0 ? (" ~" + data.strongholdDistance + "m") : "";
        if ("OK".equals(data.strongholdStatus)) {
            return "Stronghold OK" + dist + coords;
        }
        if ("WARNING_OUTSIDE_BORDER".equals(data.strongholdStatus)) {
            return "WARN: Outside border" + dist + coords;
        }
        if ("WARNING_TOO_FAR_OFF_BORDER".equals(data.strongholdStatus)) {
            return "WARN: >3000m" + dist + coords;
        }
        return "Stronghold: " + data.strongholdStatus + dist + coords;
    }

    private static List<String> getGameplayKeys() {
        List<String> keys = new ArrayList<String>();
        for (String key : SettingsRegistry.getAllKeys()) {
            if (!NON_GAMEPLAY_KEYS.contains(key)) {
                keys.add(key);
            }
        }
        return keys;
    }

    private static boolean isActiveState(String state) {
        return "COUNTDOWN".equals(state)
                || "HEAD_START".equals(state)
                || "RUNNING".equals(state)
                || "PAUSED".equals(state);
    }
}
