package com.artgreygod.topmanhunt.command;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.config.SettingsRegistry;
import com.artgreygod.topmanhunt.core.BorderMath;
import com.artgreygod.topmanhunt.core.CoHostPermissions;
import com.artgreygod.topmanhunt.core.HostPermission;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.core.MatchStateMachine;
import com.artgreygod.topmanhunt.core.PermissionManager;
import com.artgreygod.topmanhunt.core.TeamManager;
import com.artgreygod.topmanhunt.net.ManhuntPackets;
import com.artgreygod.topmanhunt.server.ManhuntManager;
import com.artgreygod.topmanhunt.server.SyncPacketBuilder;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback;
import net.minecraft.network.MessageType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.CommandSource;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Formatting;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class ManhuntCommands {
    private static final SuggestionProvider<ServerCommandSource> PLAYER_SUGGESTIONS = new SuggestionProvider<ServerCommandSource>() {
        @Override
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<ServerCommandSource> context, SuggestionsBuilder builder) {
            Set<String> names = new LinkedHashSet<String>();
            names.addAll(context.getSource().getPlayerNames());
            ManhuntManager manager = ManhuntManager.get(context.getSource().getMinecraftServer());
            if (manager != null) {
                names.addAll(manager.getTeams().getKnownNames().values());
                names.addAll(manager.getPermissions().getKnownNames().values());
            }
            return CommandSource.suggestMatching(names, builder);
        }
    };

    private static final SuggestionProvider<ServerCommandSource> SETTING_KEY_SUGGESTIONS = new SuggestionProvider<ServerCommandSource>() {
        @Override
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<ServerCommandSource> context, SuggestionsBuilder builder) {
            return CommandSource.suggestMatching(SettingsRegistry.getAllKeys(), builder);
        }
    };

    private static final SuggestionProvider<ServerCommandSource> SETTING_VALUE_SUGGESTIONS = new SuggestionProvider<ServerCommandSource>() {
        @Override
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<ServerCommandSource> context, SuggestionsBuilder builder) {
            String key;
            try {
                key = StringArgumentType.getString(context, "key");
            } catch (IllegalArgumentException ex) {
                return Suggestions.empty();
            }
            return CommandSource.suggestMatching(SettingsRegistry.getSuggestionsForKey(key), builder);
        }
    };

    private static final SuggestionProvider<ServerCommandSource> PRESET_SUGGESTIONS = new SuggestionProvider<ServerCommandSource>() {
        @Override
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<ServerCommandSource> context, SuggestionsBuilder builder) {
            ManhuntManager manager = ManhuntManager.get(context.getSource().getMinecraftServer());
            if (manager == null) {
                return Suggestions.empty();
            }
            try {
                return CommandSource.suggestMatching(manager.getPresetManager().list(), builder);
            } catch (IOException ex) {
                return Suggestions.empty();
            }
        }
    };

    private static final SuggestionProvider<ServerCommandSource> PERM_SUGGESTIONS = new SuggestionProvider<ServerCommandSource>() {
        @Override
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<ServerCommandSource> context, SuggestionsBuilder builder) {
            List<String> keys = new ArrayList<String>();
            for (HostPermission perm : HostPermission.values()) {
                keys.add(perm.getKey());
            }
            return CommandSource.suggestMatching(keys, builder);
        }
    };

    private ManhuntCommands() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register(new CommandRegistrationCallback() {
            @Override
            public void register(CommandDispatcher<ServerCommandSource> dispatcher, boolean dedicated) {
                dispatcher.register(buildRoot("manhunt"));
                dispatcher.register(buildRoot("mh"));
                registerChatCommands(dispatcher);
            }
        });
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildRoot(String rootName) {
        return CommandManager.literal(rootName)
                .requires(new java.util.function.Predicate<ServerCommandSource>() {
                    @Override
                    public boolean test(ServerCommandSource src) {
                        return true;
                    }
                })
                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                    @Override
                    public int run(CommandContext<ServerCommandSource> ctx) {
                        return executeStatus(ctx.getSource());
                    }
                })
                .then(CommandManager.literal("gui")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
                                return executeGui(ctx.getSource());
                            }
                        }))
                .then(CommandManager.literal("status")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executeStatus(ctx.getSource());
                            }
                        }))
                .then(CommandManager.literal("start")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executeStart(ctx.getSource());
                            }
                        }))
                .then(CommandManager.literal("pause")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executePause(ctx.getSource());
                            }
                        }))
                .then(CommandManager.literal("resume")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executeResume(ctx.getSource());
                            }
                        }))
                .then(CommandManager.literal("end")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executeEnd(ctx.getSource());
                            }
                        }))
                .then(CommandManager.literal("reset")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executeReset(ctx.getSource(), false);
                            }
                        })
                        .then(CommandManager.literal("confirm")
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executeReset(ctx.getSource(), true);
                                    }
                                })))
                .then(CommandManager.literal("newworld")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executeNewWorld(ctx.getSource(), false, null);
                            }
                        })
                        .then(CommandManager.literal("confirm")
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executeNewWorld(ctx.getSource(), true, null);
                                    }
                                })
                                .then(CommandManager.argument("seed", LongArgumentType.longArg())
                                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                            @Override
                                            public int run(CommandContext<ServerCommandSource> ctx) {
                                                return executeNewWorld(ctx.getSource(), true,
                                                        Long.valueOf(LongArgumentType.getLong(ctx, "seed")));
                                            }
                                        }))))
                .then(buildTeamBranch())
                .then(buildCohostBranch())
                .then(buildHostBranch())
                .then(buildSettingsBranch())
                .then(buildPresetBranch())
                .then(CommandManager.literal("border")
                        .then(CommandManager.literal("check")
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executeBorderCheck(ctx.getSource());
                                    }
                                })))
                .then(CommandManager.literal("spectate")
                        .then(CommandManager.argument("mode", StringArgumentType.word())
                                .suggests(new SuggestionProvider<ServerCommandSource>() {
                                    @Override
                                    public CompletableFuture<Suggestions> getSuggestions(CommandContext<ServerCommandSource> context, SuggestionsBuilder builder) {
                                        return CommandSource.suggestMatching(new String[]{"locked", "free"}, builder);
                                    }
                                })
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
                                        return executeSpectate(ctx.getSource(), StringArgumentType.getString(ctx, "mode"));
                                    }
                                })));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildTeamBranch() {
        return CommandManager.literal("team")
                .then(CommandManager.literal("set")
                        .then(CommandManager.argument("player", StringArgumentType.word())
                                .suggests(PLAYER_SUGGESTIONS)
                                .then(CommandManager.argument("team", StringArgumentType.word())
                                        .suggests(new SuggestionProvider<ServerCommandSource>() {
                                            @Override
                                            public CompletableFuture<Suggestions> getSuggestions(CommandContext<ServerCommandSource> context, SuggestionsBuilder builder) {
                                                return CommandSource.suggestMatching(new String[]{"runner", "hunter", "spectator"}, builder);
                                            }
                                        })
                                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                            @Override
                                            public int run(CommandContext<ServerCommandSource> ctx) {
                                                return executeTeamSet(
                                                        ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "player"),
                                                        StringArgumentType.getString(ctx, "team")
                                                );
                                            }
                                        }))))
                .then(CommandManager.literal("randomize")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executeTeamRandomize(ctx.getSource(), 1);
                            }
                        })
                        .then(CommandManager.argument("runnerCount", IntegerArgumentType.integer(1))
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executeTeamRandomize(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "runnerCount"));
                                    }
                                })))
                .then(CommandManager.literal("exclude")
                        .then(CommandManager.argument("player", StringArgumentType.word())
                                .suggests(PLAYER_SUGGESTIONS)
                                .then(CommandManager.argument("excluded", BoolArgumentType.bool())
                                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                            @Override
                                            public int run(CommandContext<ServerCommandSource> ctx) {
                                                return executeTeamExclude(
                                                        ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "player"),
                                                        BoolArgumentType.getBool(ctx, "excluded")
                                                );
                                            }
                                        }))))
                .then(CommandManager.literal("request")
                        .then(CommandManager.argument("team", StringArgumentType.word())
                                .suggests(new SuggestionProvider<ServerCommandSource>() {
                                    @Override
                                    public CompletableFuture<Suggestions> getSuggestions(CommandContext<ServerCommandSource> context, SuggestionsBuilder builder) {
                                        return CommandSource.suggestMatching(new String[]{"runner", "hunter"}, builder);
                                    }
                                })
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
                                        return executeTeamRequest(ctx.getSource(), StringArgumentType.getString(ctx, "team"));
                                    }
                                })))
                .then(CommandManager.literal("requests")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executeTeamRequests(ctx.getSource());
                            }
                        }))
                .then(CommandManager.literal("accept")
                        .then(CommandManager.argument("player", StringArgumentType.word())
                                .suggests(PLAYER_SUGGESTIONS)
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executeTeamAccept(ctx.getSource(), StringArgumentType.getString(ctx, "player"));
                                    }
                                })))
                .then(CommandManager.literal("list")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executeTeamList(ctx.getSource());
                            }
                        }));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildCohostBranch() {
        return CommandManager.literal("cohost")
                .then(CommandManager.literal("add")
                        .then(CommandManager.argument("player", StringArgumentType.word())
                                .suggests(PLAYER_SUGGESTIONS)
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executeCohostAdd(ctx.getSource(), StringArgumentType.getString(ctx, "player"));
                                    }
                                })))
                .then(CommandManager.literal("remove")
                        .then(CommandManager.argument("player", StringArgumentType.word())
                                .suggests(PLAYER_SUGGESTIONS)
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executeCohostRemove(ctx.getSource(), StringArgumentType.getString(ctx, "player"));
                                    }
                                })))
                .then(CommandManager.literal("perm")
                        .then(CommandManager.argument("player", StringArgumentType.word())
                                .suggests(PLAYER_SUGGESTIONS)
                                .then(CommandManager.argument("perm", StringArgumentType.word())
                                        .suggests(PERM_SUGGESTIONS)
                                        .then(CommandManager.argument("allowed", BoolArgumentType.bool())
                                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                                    @Override
                                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                                        return executeCohostPerm(
                                                                ctx.getSource(),
                                                                StringArgumentType.getString(ctx, "player"),
                                                                StringArgumentType.getString(ctx, "perm"),
                                                                BoolArgumentType.getBool(ctx, "allowed")
                                                        );
                                                    }
                                                })))))
                .then(CommandManager.literal("list")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executeCohostList(ctx.getSource());
                            }
                        }));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildHostBranch() {
        return CommandManager.literal("host")
                .then(CommandManager.literal("transfer")
                        .then(CommandManager.argument("player", StringArgumentType.word())
                                .suggests(PLAYER_SUGGESTIONS)
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executeHostTransfer(ctx.getSource(), StringArgumentType.getString(ctx, "player"));
                                    }
                                })));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildSettingsBranch() {
        return CommandManager.literal("settings")
                .then(CommandManager.literal("list")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executeSettingsList(ctx.getSource());
                            }
                        }))
                .then(CommandManager.literal("get")
                        .then(CommandManager.argument("key", StringArgumentType.word())
                                .suggests(SETTING_KEY_SUGGESTIONS)
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executeSettingsGet(ctx.getSource(), StringArgumentType.getString(ctx, "key"));
                                    }
                                })))
                .then(CommandManager.literal("set")
                        .then(CommandManager.argument("key", StringArgumentType.word())
                                .suggests(SETTING_KEY_SUGGESTIONS)
                                .then(CommandManager.argument("value", StringArgumentType.greedyString())
                                        .suggests(SETTING_VALUE_SUGGESTIONS)
                                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                            @Override
                                            public int run(CommandContext<ServerCommandSource> ctx) {
                                                return executeSettingsSet(
                                                        ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "key"),
                                                        StringArgumentType.getString(ctx, "value")
                                                );
                                            }
                                        }))));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildPresetBranch() {
        return CommandManager.literal("preset")
                .then(CommandManager.literal("list")
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) {
                                return executePresetList(ctx.getSource());
                            }
                        }))
                .then(CommandManager.literal("save")
                        .then(CommandManager.argument("name", StringArgumentType.greedyString())
                                .suggests(PRESET_SUGGESTIONS)
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executePresetSave(ctx.getSource(), StringArgumentType.getString(ctx, "name"));
                                    }
                                })))
                .then(CommandManager.literal("load")
                        .then(CommandManager.argument("name", StringArgumentType.greedyString())
                                .suggests(PRESET_SUGGESTIONS)
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executePresetLoad(ctx.getSource(), StringArgumentType.getString(ctx, "name"));
                                    }
                                })))
                .then(CommandManager.literal("delete")
                        .then(CommandManager.argument("name", StringArgumentType.greedyString())
                                .suggests(PRESET_SUGGESTIONS)
                                .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                                    @Override
                                    public int run(CommandContext<ServerCommandSource> ctx) {
                                        return executePresetDelete(ctx.getSource(), StringArgumentType.getString(ctx, "name"));
                                    }
                                })));
    }

    private static void registerChatCommands(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("tc")
                .requires(new java.util.function.Predicate<ServerCommandSource>() {
                    @Override
                    public boolean test(ServerCommandSource src) {
                        return true;
                    }
                })
                .then(CommandManager.argument("message", StringArgumentType.greedyString())
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
                                return executeTeamChat(ctx.getSource(), StringArgumentType.getString(ctx, "message"));
                            }
                        })));

        dispatcher.register(CommandManager.literal("gc")
                .requires(new java.util.function.Predicate<ServerCommandSource>() {
                    @Override
                    public boolean test(ServerCommandSource src) {
                        return true;
                    }
                })
                .then(CommandManager.argument("message", StringArgumentType.greedyString())
                        .executes(new com.mojang.brigadier.Command<ServerCommandSource>() {
                            @Override
                            public int run(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
                                return executeGlobalChat(ctx.getSource(), StringArgumentType.getString(ctx, "message"));
                            }
                        })));
    }

    private static ManhuntManager requireManager(ServerCommandSource source) {
        ManhuntManager manager = ManhuntManager.get(source.getMinecraftServer());
        if (manager == null) {
            source.sendError(new TranslatableText("top-manhunt.error.not_initialized"));
        }
        return manager;
    }

    private static int executeGui(ServerCommandSource source) throws CommandSyntaxException {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        ServerPlayerEntity player = source.getPlayer();
        ManhuntPackets.sendGuiSync(player, SyncPacketBuilder.buildGuiSync(source.getMinecraftServer(), manager, player, "", null, false), true);
        return 1;
    }

    private static int executeStatus(ServerCommandSource source) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        MatchStateMachine sm = manager.getStateMachine();
        ManhuntSettings settings = manager.getSettings();
        PermissionManager.ActorContext actor = manager.buildActorContext(source);
        String roleKey;
        if (manager.getPermissions().isMainHost(actor)) {
            roleKey = "top-manhunt.role.main_host";
        } else if (manager.getPermissions().isCoHost(actor)) {
            roleKey = "top-manhunt.role.co_host";
        } else {
            roleKey = "top-manhunt.role.viewer";
        }

        int runnerCount = manager.getTeams().getPlayersOnTeam(ManhuntTeam.RUNNER).size();
        int hunterCount = manager.getTeams().getPlayersOnTeam(ManhuntTeam.HUNTER).size();
        int spectatorCount = manager.getTeams().getOnlineSpectators(manager.getOnlinePlayerUuids()).size();
        long elapsedSeconds = sm.getElapsedMatchTicks() / 20L;

        source.sendFeedback(new TranslatableText(
                "top-manhunt.command.status.header",
                TopManhuntMod.getModVersion(),
                sm.getState().name(),
                Long.valueOf(elapsedSeconds),
                new TranslatableText(roleKey)
        ), false);
        source.sendFeedback(new TranslatableText(
                "top-manhunt.command.status.teams",
                Integer.valueOf(runnerCount),
                Integer.valueOf(hunterCount),
                Integer.valueOf(spectatorCount)
        ), false);
        source.sendFeedback(new TranslatableText(
                "top-manhunt.command.status.world",
                settings.centerMode.name(),
                settings.borderType.name(),
                Integer.valueOf(settings.borderSize)
        ), false);
        if (sm.getState().isActiveMatch() && manager.getRuntimeData().hasActiveCenter()) {
            source.sendFeedback(new TranslatableText(
                    "top-manhunt.command.status.active_center",
                    Integer.valueOf(manager.getRuntimeData().getActiveCenterX()),
                    Integer.valueOf(manager.getRuntimeData().getActiveCenterZ())
            ).formatted(Formatting.AQUA), false);
        }
        if (sm.getState() == MatchState.PAUSED) {
            String reason = sm.getPauseReason().isEmpty() ? "Paused" : sm.getPauseReason();
            source.sendFeedback(new TranslatableText("top-manhunt.command.status.paused", reason)
                    .formatted(Formatting.YELLOW), false);
        }
        List<String> offlineRunners = manager.getDisconnectTracker().getOfflineRunnerNames();
        if (!offlineRunners.isEmpty()) {
            source.sendFeedback(new TranslatableText("top-manhunt.command.status.offline_runners", joinOrNone(offlineRunners))
                    .formatted(Formatting.YELLOW), false);
        }
        return 1;
    }

    private static int executeStart(ServerCommandSource source) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.START_MATCH)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        if (manager.getStateMachine().getState() != MatchState.LOBBY) {
            source.sendError(new TranslatableText("top-manhunt.error.lobby_only"));
            return 0;
        }
        if (!manager.getTeams().hasMinimumTeams()) {
            source.sendError(new TranslatableText("top-manhunt.error.need_runner_and_hunter"));
            return 0;
        }
        ManhuntManager.StartMatchResult result = manager.startMatchDetailed();
        if (!result.isOk()) {
            source.sendError(result.getErrorMessage() != null
                    ? result.getErrorMessage()
                    : new TranslatableText("top-manhunt.error.cannot_start"));
            return 0;
        }
        source.sendFeedback(new TranslatableText("top-manhunt.command.start.success",
                manager.getStateMachine().getState().name()), true);
        return 1;
    }

    private static int executePause(ServerCommandSource source) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.PAUSE_RESUME)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        if (!manager.pauseMatch("Paused by " + source.getName())) {
            source.sendError(new TranslatableText("top-manhunt.error.cannot_pause"));
            return 0;
        }
        source.sendFeedback(new TranslatableText("top-manhunt.command.pause.success", source.getName()), true);
        return 1;
    }

    private static int executeResume(ServerCommandSource source) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.PAUSE_RESUME)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        if (!manager.resumeMatch(source.getName())) {
            source.sendError(new TranslatableText("top-manhunt.error.cannot_resume"));
            return 0;
        }
        source.sendFeedback(new TranslatableText("top-manhunt.command.resume.success", source.getName()), true);
        return 1;
    }

    private static int executeEnd(ServerCommandSource source) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.isMainHost(source)) {
            source.sendError(new TranslatableText("top-manhunt.error.main_host_only"));
            return 0;
        }
        if (!manager.endMatch()) {
            source.sendError(new TranslatableText("top-manhunt.error.cannot_end"));
            return 0;
        }
        source.sendFeedback(new TranslatableText("top-manhunt.command.end.success"), true);
        return 1;
    }

    private static int executeReset(ServerCommandSource source, boolean confirmed) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.RESET)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        if (manager.getStateMachine().getState().isActiveMatch() && !confirmed) {
            source.sendError(new TranslatableText("top-manhunt.command.reset.confirm_required"));
            return 0;
        }
        manager.resetMatch();
        source.sendFeedback(new TranslatableText("top-manhunt.command.reset.success"), true);
        return 1;
    }

    private static int executeNewWorld(ServerCommandSource source, boolean confirmed, Long seed) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.isMainHost(source)) {
            source.sendError(new TranslatableText("top-manhunt.error.main_host_only"));
            return 0;
        }
        if (!confirmed) {
            source.sendError(new TranslatableText("top-manhunt.command.newworld.confirm_required"));
            return 0;
        }
        String error = manager.requestWorldRegeneration(seed, source.getName());
        if (error != null) {
            source.sendError(new TranslatableText(error));
            return 0;
        }
        source.sendFeedback(new TranslatableText("top-manhunt.command.newworld.success"), true);
        return 1;
    }

    private static int executeTeamSet(ServerCommandSource source, String playerName, String teamKey) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.ASSIGN_TEAMS)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        ManhuntTeam targetTeam = ManhuntTeam.fromKey(teamKey);
        if (targetTeam == null) {
            source.sendError(new TranslatableText("top-manhunt.error.invalid_team", teamKey));
            return 0;
        }
        ManhuntManager.ResolvedPlayer resolved = manager.resolvePlayer(playerName);
        if (resolved == null) {
            source.sendError(new TranslatableText("top-manhunt.error.player_not_found", playerName));
            return 0;
        }
        TeamManager.OperationResult result = manager.getTeams().setTeamForMatchState(
                resolved.getUuid(),
                resolved.getName(),
                targetTeam,
                manager.getStateMachine().getState()
        );
        if (!result.isOk()) {
            source.sendError(new TranslatableText(result.getErrorKey()));
            return 0;
        }
        manager.syncPlayerScoreboardTeam(resolved.getUuid(), resolved.getName());
        if (manager.getStateMachine().getState().isActiveMatch() && targetTeam == ManhuntTeam.HUNTER && resolved.isOnline()) {
            ServerPlayerEntity online = source.getMinecraftServer().getPlayerManager().getPlayer(resolved.getUuid());
            if (online != null && !manager.getHandshakeManager().isPending(online.getUuid())) {
                manager.onLateHunterAdded(online);
            }
        }
        manager.saveWorldData();
        source.sendFeedback(new TranslatableText("top-manhunt.command.team.set.success", resolved.getName(), targetTeam.getKey()), true);
        return 1;
    }

    private static int executeTeamRandomize(ServerCommandSource source, int runnerCount) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.ASSIGN_TEAMS)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        TeamManager.OperationResult result = manager.randomizeTeams(runnerCount);
        if (!result.isOk()) {
            source.sendError(new TranslatableText(result.getErrorKey()));
            return 0;
        }
        source.sendFeedback(new TranslatableText("top-manhunt.command.team.randomize.success", Integer.valueOf(runnerCount)), true);
        return 1;
    }

    private static int executeTeamExclude(ServerCommandSource source, String playerName, boolean excluded) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.ASSIGN_TEAMS)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        ManhuntManager.ResolvedPlayer resolved = manager.resolvePlayer(playerName);
        if (resolved == null) {
            source.sendError(new TranslatableText("top-manhunt.error.player_not_found", playerName));
            return 0;
        }
        manager.getTeams().setExcludedFromRandomize(resolved.getUuid(), resolved.getName(), excluded);
        manager.saveWorldData();
        source.sendFeedback(new TranslatableText("top-manhunt.command.team.exclude.success", resolved.getName(), Boolean.toString(excluded)), true);
        return 1;
    }

    private static int executeTeamRequest(ServerCommandSource source, String teamKey) throws CommandSyntaxException {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        ServerPlayerEntity player = source.getPlayer();
        ManhuntTeam requested = ManhuntTeam.fromKey(teamKey);
        if (requested == null || requested == ManhuntTeam.SPECTATOR) {
            source.sendError(new TranslatableText("top-manhunt.error.invalid_team_request"));
            return 0;
        }
        TeamManager.OperationResult result = manager.getTeams().requestTeam(
                player.getUuid(),
                player.getGameProfile().getName(),
                requested,
                manager.getStateMachine().getState()
        );
        if (!result.isOk()) {
            source.sendError(new TranslatableText(result.getErrorKey()));
            return 0;
        }
        source.sendFeedback(new TranslatableText("top-manhunt.command.team.request.sent", requested.getKey()), false);
        Text notify = new TranslatableText("top-manhunt.command.team.request.notify",
                player.getGameProfile().getName(), requested.getKey());
        for (ServerPlayerEntity online : source.getMinecraftServer().getPlayerManager().getPlayerList()) {
            if (!online.getUuid().equals(player.getUuid())
                    && manager.hasPermission(online.getCommandSource(), HostPermission.ASSIGN_TEAMS)) {
                online.sendMessage(notify, false);
            }
        }
        return 1;
    }

    private static int executeTeamRequests(ServerCommandSource source) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.ASSIGN_TEAMS)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        Map<UUID, ManhuntTeam> pending = manager.getTeams().getPendingRequests();
        if (pending.isEmpty()) {
            source.sendFeedback(new TranslatableText("top-manhunt.command.team.requests.empty"), false);
            return 1;
        }
        source.sendFeedback(new TranslatableText("top-manhunt.command.team.requests.header", Integer.valueOf(pending.size())), false);
        for (Map.Entry<UUID, ManhuntTeam> entry : pending.entrySet()) {
            String name = manager.getDisplayNameForUuid(entry.getKey());
            source.sendFeedback(new LiteralText(" - " + name + " -> " + entry.getValue().getKey()), false);
        }
        return 1;
    }

    private static int executeTeamAccept(ServerCommandSource source, String playerName) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.ASSIGN_TEAMS)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        ManhuntManager.ResolvedPlayer resolved = manager.resolvePlayer(playerName);
        if (resolved == null) {
            source.sendError(new TranslatableText("top-manhunt.error.player_not_found", playerName));
            return 0;
        }
        TeamManager.OperationResult result = manager.getTeams().acceptRequest(resolved.getUuid(), manager.getStateMachine().getState());
        if (!result.isOk()) {
            source.sendError(new TranslatableText(result.getErrorKey()));
            return 0;
        }
        ManhuntTeam assigned = manager.getTeams().getTeam(resolved.getUuid());
        manager.syncPlayerScoreboardTeam(resolved.getUuid(), resolved.getName());
        manager.saveWorldData();
        source.sendFeedback(new TranslatableText("top-manhunt.command.team.accept.success", resolved.getName(), assigned.getKey()), true);
        return 1;
    }

    private static int executeTeamList(ServerCommandSource source) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        List<String> runners = formatUuidNames(manager, manager.getTeams().getPlayersOnTeam(ManhuntTeam.RUNNER));
        List<String> hunters = formatUuidNames(manager, manager.getTeams().getPlayersOnTeam(ManhuntTeam.HUNTER));
        List<String> spectators = formatUuidNames(manager, manager.getTeams().getOnlineSpectators(manager.getOnlinePlayerUuids()));

        source.sendFeedback(new TranslatableText("top-manhunt.command.team.list.runners", joinOrNone(runners))
                .formatted(Formatting.GREEN), false);
        source.sendFeedback(new TranslatableText("top-manhunt.command.team.list.hunters", joinOrNone(hunters))
                .formatted(Formatting.RED), false);
        source.sendFeedback(new TranslatableText("top-manhunt.command.team.list.spectators", joinOrNone(spectators))
                .formatted(Formatting.GRAY), false);
        return 1;
    }

    private static int executeCohostAdd(ServerCommandSource source, String playerName) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.isMainHost(source)) {
            source.sendError(new TranslatableText("top-manhunt.error.main_host_only"));
            return 0;
        }
        ManhuntManager.ResolvedPlayer resolved = manager.resolvePlayer(playerName);
        if (resolved == null) {
            source.sendError(new TranslatableText("top-manhunt.error.player_not_found", playerName));
            return 0;
        }
        if (manager.isTargetMainHost(resolved)) {
            source.sendError(new TranslatableText("top-manhunt.error.target_is_main_host"));
            return 0;
        }
        manager.getPermissions().addCoHost(resolved.getUuid(), resolved.getName());
        manager.saveWorldData();
        source.sendFeedback(new TranslatableText("top-manhunt.command.cohost.add.success", resolved.getName()), true);
        return 1;
    }

    private static int executeCohostRemove(ServerCommandSource source, String playerName) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.isMainHost(source)) {
            source.sendError(new TranslatableText("top-manhunt.error.main_host_only"));
            return 0;
        }
        ManhuntManager.ResolvedPlayer resolved = manager.resolvePlayer(playerName);
        if (resolved == null) {
            source.sendError(new TranslatableText("top-manhunt.error.player_not_found", playerName));
            return 0;
        }
        if (manager.isTargetMainHost(resolved)) {
            source.sendError(new TranslatableText("top-manhunt.error.target_is_main_host"));
            return 0;
        }
        boolean removed = manager.getPermissions().removeCoHost(
                resolved.getUuid(),
                resolved.getName(),
                resolved.getVanillaOpLevel() >= 2
        );
        if (!removed) {
            source.sendError(new TranslatableText("top-manhunt.error.not_a_cohost", resolved.getName()));
            return 0;
        }
        manager.saveWorldData();
        source.sendFeedback(new TranslatableText("top-manhunt.command.cohost.remove.success", resolved.getName()), true);
        return 1;
    }

    private static int executeCohostPerm(ServerCommandSource source, String playerName, String permKey, boolean allowed) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.isMainHost(source)) {
            source.sendError(new TranslatableText("top-manhunt.error.main_host_only"));
            return 0;
        }
        HostPermission perm = HostPermission.fromKey(permKey);
        if (perm == null) {
            source.sendError(new TranslatableText("top-manhunt.error.invalid_permission", permKey));
            return 0;
        }
        ManhuntManager.ResolvedPlayer resolved = manager.resolvePlayer(playerName);
        if (resolved == null) {
            source.sendError(new TranslatableText("top-manhunt.error.player_not_found", playerName));
            return 0;
        }
        if (manager.isTargetMainHost(resolved)) {
            source.sendError(new TranslatableText("top-manhunt.error.target_is_main_host"));
            return 0;
        }
        PermissionManager perms = manager.getPermissions();
        if (!perms.getExplicitCoHosts().contains(resolved.getUuid()) && resolved.getVanillaOpLevel() < 2) {
            perms.addCoHost(resolved.getUuid(), resolved.getName());
        }
        perms.setCoHostPermission(resolved.getUuid(), resolved.getName(), perm, allowed);
        manager.saveWorldData();
        source.sendFeedback(new TranslatableText("top-manhunt.command.cohost.perm.success",
                resolved.getName(), perm.getKey(), Boolean.toString(allowed)), true);
        return 1;
    }

    private static int executeCohostList(ServerCommandSource source) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        Set<UUID> cohosts = new LinkedHashSet<UUID>(manager.getPermissions().getExplicitCoHosts());
        for (ServerPlayerEntity online : source.getMinecraftServer().getPlayerManager().getPlayerList()) {
            PermissionManager.ActorContext ctx = manager.buildActorContext(online.getCommandSource());
            if (manager.getPermissions().isCoHost(ctx)) {
                cohosts.add(online.getUuid());
            }
        }
        if (cohosts.isEmpty()) {
            source.sendFeedback(new TranslatableText("top-manhunt.command.cohost.list.empty"), false);
            return 1;
        }
        source.sendFeedback(new TranslatableText("top-manhunt.command.cohost.list.header", Integer.valueOf(cohosts.size())), false);
        for (UUID id : cohosts) {
            CoHostPermissions p = manager.getPermissions().getEffectiveCoHostPermissions(id);
            source.sendFeedback(new LiteralText(" - " + manager.getDisplayNameForUuid(id) + ": " + p.toKeyMap()), false);
        }
        return 1;
    }

    private static int executeHostTransfer(ServerCommandSource source, String playerName) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.isMainHost(source)) {
            source.sendError(new TranslatableText("top-manhunt.error.main_host_only"));
            return 0;
        }
        ManhuntManager.ResolvedPlayer resolved = manager.resolvePlayer(playerName);
        if (resolved == null) {
            source.sendError(new TranslatableText("top-manhunt.error.player_not_found", playerName));
            return 0;
        }
        manager.getPermissions().transferMainHost(resolved.getUuid(), resolved.getName());
        manager.saveWorldData();
        source.sendFeedback(new TranslatableText("top-manhunt.command.host.transfer.success", resolved.getName()), true);
        return 1;
    }

    private static int executeSettingsList(ServerCommandSource source) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        ManhuntSettings settings = manager.getSettings();
        List<String> keys = SettingsRegistry.getAllKeys();
        source.sendFeedback(new TranslatableText("top-manhunt.command.settings.list.header", Integer.valueOf(keys.size())), false);
        for (String key : keys) {
            String value = SettingsRegistry.get(settings, key);
            source.sendFeedback(new LiteralText("  " + key + " = " + value), false);
        }
        return 1;
    }

    private static int executeSettingsGet(ServerCommandSource source, String key) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!SettingsRegistry.hasKey(key)) {
            source.sendError(new TranslatableText("top-manhunt.error.unknown_setting", key));
            return 0;
        }
        String value = SettingsRegistry.get(manager.getSettings(), key);
        source.sendFeedback(new TranslatableText("top-manhunt.command.settings.get", key, value), false);
        return 1;
    }

    private static int executeSettingsSet(ServerCommandSource source, String key, String rawValue) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!SettingsRegistry.hasKey(key)) {
            source.sendError(new TranslatableText("top-manhunt.error.unknown_setting", key));
            return 0;
        }
        if (!manager.canEditSetting(source, key)) {
            if (SettingsRegistry.isMainHostOnly(key)) {
                source.sendError(new TranslatableText("top-manhunt.error.main_host_only"));
            } else {
                source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            }
            return 0;
        }
        if (!manager.getStateMachine().getState().isSettingsEditable()) {
            source.sendError(new TranslatableText("top-manhunt.error.settings_locked"));
            return 0;
        }
        SettingsRegistry.SetResult result = SettingsRegistry.set(manager.getSettings(), key, rawValue);
        if (!result.isOk()) {
            source.sendError(new LiteralText(result.getValueOrError()));
            return 0;
        }
        if (key.startsWith("friendlyFire.") || "nametags.hideEnemy".equals(key)) {
            manager.syncScoreboardRulesAndTeams();
        }
        manager.saveWorldData();
        source.sendFeedback(new TranslatableText("top-manhunt.command.settings.set.success", key, result.getValueOrError()), true);
        if (key.startsWith("center.") || key.startsWith("border.")) {
            if (manager.getSettings().borderType == SettingEnums.BorderType.OFF) {
                manager.getWorldBorderManager().restoreVanillaBorders(source.getMinecraftServer());
            }
            BorderMath.StrongholdCheckResult check = manager.getWorldBorderManager().checkCurrentSetup(source.getMinecraftServer(), manager);
            if (check.isWarning()) {
                sendStrongholdCheckFeedback(source, check, manager.getSettings(), false);
            }
        }
        return 1;
    }

    private static int executePresetList(ServerCommandSource source) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        try {
            List<String> presets = manager.getPresetManager().list();
            if (presets.isEmpty()) {
                source.sendFeedback(new TranslatableText("top-manhunt.command.preset.list.empty"), false);
            } else {
                source.sendFeedback(new TranslatableText("top-manhunt.command.preset.list.entries", joinOrNone(presets)), false);
            }
            return 1;
        } catch (IOException ex) {
            source.sendError(new LiteralText("Failed to list presets: " + ex.getMessage()));
            return 0;
        }
    }

    private static int executePresetSave(ServerCommandSource source, String name) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.CHANGE_SETTINGS)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        try {
            manager.getPresetManager().save(name, manager.getSettings());
            source.sendFeedback(new TranslatableText("top-manhunt.command.preset.save.success", name.trim()), true);
            return 1;
        } catch (IllegalArgumentException ex) {
            source.sendError(new LiteralText(ex.getMessage()));
            return 0;
        } catch (IOException ex) {
            source.sendError(new LiteralText("Failed to save preset: " + ex.getMessage()));
            return 0;
        }
    }

    private static int executePresetLoad(ServerCommandSource source, String name) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.CHANGE_SETTINGS)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        if (!manager.getStateMachine().getState().isSettingsEditable()) {
            source.sendError(new TranslatableText("top-manhunt.error.settings_locked"));
            return 0;
        }
        try {
            ManhuntSettings loaded = manager.getPresetManager().load(name);
            manager.getWorldData().setSettings(loaded);
            manager.syncScoreboardRulesAndTeams();
            if (loaded.borderType == SettingEnums.BorderType.OFF) {
                manager.getWorldBorderManager().restoreVanillaBorders(source.getMinecraftServer());
            }
            source.sendFeedback(new TranslatableText("top-manhunt.command.preset.load.success", name.trim()), true);
            BorderMath.StrongholdCheckResult check = manager.getWorldBorderManager().checkCurrentSetup(source.getMinecraftServer(), manager);
            if (check.isWarning()) {
                sendStrongholdCheckFeedback(source, check, loaded, false);
            }
            return 1;
        } catch (IllegalArgumentException ex) {
            source.sendError(new LiteralText(ex.getMessage()));
            return 0;
        } catch (IOException ex) {
            source.sendError(new LiteralText("Failed to load preset: " + ex.getMessage()));
            return 0;
        }
    }

    private static int executePresetDelete(ServerCommandSource source, String name) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        if (!manager.hasPermission(source, HostPermission.CHANGE_SETTINGS)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        try {
            boolean deleted = manager.getPresetManager().delete(name);
            if (!deleted) {
                source.sendError(new TranslatableText("top-manhunt.command.preset.not_found", name.trim()));
                return 0;
            }
            source.sendFeedback(new TranslatableText("top-manhunt.command.preset.delete.success", name.trim()), true);
            return 1;
        } catch (IllegalArgumentException ex) {
            source.sendError(new LiteralText(ex.getMessage()));
            return 0;
        } catch (IOException ex) {
            source.sendError(new LiteralText("Failed to delete preset: " + ex.getMessage()));
            return 0;
        }
    }

    private static int executeBorderCheck(ServerCommandSource source) {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        PermissionManager.ActorContext actor = manager.buildActorContext(source);
        if (!manager.getPermissions().isMainHost(actor) && !manager.getPermissions().isCoHost(actor)) {
            source.sendError(new TranslatableText("top-manhunt.error.no_permission"));
            return 0;
        }
        ManhuntSettings s = manager.getSettings();
        BorderMath.StrongholdCheckResult check = manager.getWorldBorderManager().checkCurrentSetup(source.getMinecraftServer(), manager);
        int displayX = (manager.getStateMachine().getState().isActiveMatch() && manager.getRuntimeData().hasActiveCenter())
                ? manager.getRuntimeData().getActiveCenterX()
                : (s.centerMode == SettingEnums.CenterMode.FIXED ? s.centerX : check.getCheckedCenterX());
        int displayZ = (manager.getStateMachine().getState().isActiveMatch() && manager.getRuntimeData().hasActiveCenter())
                ? manager.getRuntimeData().getActiveCenterZ()
                : (s.centerMode == SettingEnums.CenterMode.FIXED ? s.centerZ : check.getCheckedCenterZ());
        BorderMath.DimensionBorder owBorder = BorderMath.forDimension("minecraft:overworld", displayX, displayZ, s);
        BorderMath.DimensionBorder netherBorder = BorderMath.forDimension("minecraft:the_nether", displayX, displayZ, s);
        String owSizeStr = owBorder.isEnabled() ? Integer.toString((int) Math.round(owBorder.getSize())) : "OFF";
        String netherSizeStr = netherBorder.isEnabled() ? Integer.toString((int) Math.round(netherBorder.getSize())) : "OFF";

        source.sendFeedback(new TranslatableText(
                "top-manhunt.command.border.check.summary",
                s.centerMode.name(),
                Integer.valueOf(displayX),
                Integer.valueOf(displayZ),
                s.borderType.name(),
                owSizeStr,
                s.borderNetherMode.name(),
                netherSizeStr
        ), false);
        sendStrongholdCheckFeedback(source, check, s, true);
        return 1;
    }

    private static void sendStrongholdCheckFeedback(
            ServerCommandSource source,
            BorderMath.StrongholdCheckResult check,
            ManhuntSettings settings,
            boolean includeCoords
    ) {
        if (check == null) {
            return;
        }
        int dist = check.isStrongholdFound() ? (int) Math.round(check.getDistanceFromCenter()) : -1;
        String shX = includeCoords && check.isStrongholdFound() ? Integer.toString(check.getStrongholdX()) : "?";
        String shZ = includeCoords && check.isStrongholdFound() ? Integer.toString(check.getStrongholdZ()) : "?";
        switch (check.getStatus()) {
            case OK:
                source.sendFeedback(new TranslatableText(
                        "top-manhunt.border.stronghold.ok",
                        shX, shZ, Integer.valueOf(dist), Integer.valueOf(settings.borderStrongholdMargin)
                ).formatted(Formatting.GREEN), false);
                break;
            case WARNING_OUTSIDE_BORDER:
                source.sendFeedback(new TranslatableText(
                        "top-manhunt.border.stronghold.warn_outside",
                        shX, shZ, Integer.valueOf(dist), Integer.valueOf(settings.borderSize / 2)
                ).formatted(Formatting.RED), false);
                break;
            case WARNING_NO_STRONGHOLD_IN_WORLD:
                source.sendFeedback(new TranslatableText("top-manhunt.border.stronghold.warn_none")
                        .formatted(Formatting.RED), false);
                break;
            case WARNING_TOO_FAR_OFF_BORDER:
                source.sendFeedback(new TranslatableText(
                        "top-manhunt.border.stronghold.warn_far_off",
                        shX, shZ, Integer.valueOf(dist)
                ).formatted(Formatting.YELLOW), false);
                break;
            case RANDOM_DEFERRED:
                source.sendFeedback(new TranslatableText(
                        "top-manhunt.border.stronghold.random_ok",
                        Integer.valueOf(settings.centerRandomMinDistance),
                        Integer.valueOf(settings.centerRandomMaxDistance)
                ).formatted(Formatting.GREEN), false);
                break;
        }
    }

    private static int executeSpectate(ServerCommandSource source, String modeRaw) throws CommandSyntaxException {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        ServerPlayerEntity player = source.getPlayer();
        if (!manager.getSettings().spectatorAllowSecondaryMode) {
            source.sendError(new TranslatableText("top-manhunt.error.spectate_mode_disabled"));
            return 0;
        }
        if (manager.getTeams().getTeam(player.getUuid()) != ManhuntTeam.SPECTATOR && !player.isSpectator()) {
            source.sendError(new TranslatableText("top-manhunt.error.spectators_only"));
            return 0;
        }
        SettingEnums.SpectatorMode mode;
        if ("locked".equalsIgnoreCase(modeRaw)) {
            mode = SettingEnums.SpectatorMode.LOCKED;
        } else if ("free".equalsIgnoreCase(modeRaw)) {
            mode = SettingEnums.SpectatorMode.FREE;
        } else {
            source.sendError(new TranslatableText("top-manhunt.error.invalid_spectate_mode", modeRaw));
            return 0;
        }
        manager.getRuntimeData().setSpectatorModeOverride(player.getUuid(), mode);
        manager.getSpectatorManager().onModeChanged(source.getMinecraftServer(), manager, player, mode);
        manager.saveWorldData();
        source.sendFeedback(new TranslatableText("top-manhunt.command.spectate.set", mode.name()), false);
        return 1;
    }

    private static int executeTeamChat(ServerCommandSource source, String message) throws CommandSyntaxException {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        ServerPlayerEntity sender = source.getPlayer();
        if (manager.isPlayerMuted(sender)) {
            source.sendError(new TranslatableText("top-manhunt.chat.muted"));
            return 0;
        }
        manager.sendTeamChat(sender, message);
        return 1;
    }

    private static int executeGlobalChat(ServerCommandSource source, String message) throws CommandSyntaxException {
        ManhuntManager manager = requireManager(source);
        if (manager == null) {
            return 0;
        }
        ServerPlayerEntity sender = source.getPlayer();
        if (manager.isPlayerMuted(sender)) {
            source.sendError(new TranslatableText("top-manhunt.chat.muted"));
            return 0;
        }
        Text formatted = new TranslatableText("top-manhunt.chat.global_format", sender.getDisplayName(), message);
        source.getMinecraftServer().getPlayerManager().broadcastChatMessage(formatted, MessageType.CHAT, sender.getUuid());
        return 1;
    }

    private static List<String> formatUuidNames(ManhuntManager manager, List<UUID> uuids) {
        List<String> names = new ArrayList<String>(uuids.size());
        for (UUID id : uuids) {
            names.add(manager.getDisplayNameForUuid(id));
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    private static String joinOrNone(List<String> items) {
        if (items == null || items.isEmpty()) {
            return "(none)";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(items.get(i));
        }
        return sb.toString();
    }
}
