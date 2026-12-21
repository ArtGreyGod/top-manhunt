# Handoff: TOP Manhunt mod (MC 1.16.1 Fabric)
Date: 2026-12-21

## Goal
Maintain/extend the `top-manhunt` mod. Spec (source of truth, don't re-ask `[C]`/`[P]` items): `SPEC.md`, kept outside this repo; ask the user for it if needed.

## Done
- M0–M7 complete. Latest release **v0.2.4**, repo `ArtGreyGod/top-manhunt` (public). Clone: `git clone https://github.com/ArtGreyGod/top-manhunt.git`.
- 0.2.0: GUI/HUD overhaul (flat UI, localized server feedback, HUD layout screen); protocol v2.
- 0.2.1: freeze fix (snap frozen players back via `requestTeleport` in `ServerPlayNetworkHandlerMixin#onPlayerMove`).
- 0.2.2: vehicle freeze (`onVehicleMove` mixin + `ManhuntManager.holdVehicle`).
- 0.2.3 (released 2026-12-19): smoke test moved to its own source set `src/smokeTest` (mod `top-manhunt-smoke-test`), because CurseForge bans test code in release jars. Same CI command. Packaged jar checked on a dedicated server next to 0.2.2.
- 0.2.4 (2026-12-21, protocol v3): runner teammate arrows in the HUD (`hud.allowTeammateCompass`, positions only sent to runners); lobby lockdown in LOBBY/ENDED (`ManhuntManager.isLobbyProtected`, creative exempt, void still kills); **New world** button / `/mh newworld confirm [seed]` (main host): stops the server and `WorldRegenerator` wipes dimensions + player data and rewrites the seed in `level.dat` from `onServerStopped`; host must start the server again. Fixed locked-spectator camera stuck on a smeared view after a cross-dimension attach (`SpectatorManager.attachSpectatorToTarget`).
- User now hosts on a dedicated server (no LAN).
- Publishing texts and logo: kept outside this repo on the original Mac.
- README: screenshots (`docs/screenshots/`), hosting = Open to LAN over Tailscale (e4mc Retro dropped: frequent disconnects).

## Next steps
- User to playtest freezes (pause; head start; boats/horses), lobby lockdown, teammate arrows, the spectator camera fix and New world. Fix whatever they report.
- Optional: set GitHub repo description (drafted, not set): "Manhunt for Minecraft 1.16.1 (Fabric). Runners race to beat the Ender Dragon while hunters track them with a compass. Includes lives, world borders, a live HUD, and an in-game control panel for the host."

## Decisions and requirements
- Push directly to `main`; commit trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Release flow: bump `gradle.properties mod_version`, fallback in `TopManhuntMod.getModVersion()`, jar names in README → build → push → wait CI green → `git tag -a vX.Y.Z` + push → release job attaches jar → `gh release edit --notes-file` with player-facing notes. Join check needs exact version match: everyone must update.
- Bump `TopManhuntMod.PROTOCOL_VERSION` only on wire-format changes.
- All player text in `assets/top-manhunt/lang/en_us.json` (ARCH-7). Prefix keys ending in `.` are skipped by `LangKeysTest`; dynamic keys covered by `GuiLangCoverageTest`.
- Verify Yarn names with `javap` on `.gradle/loom-cache/minecraftMaven/.../minecraft-merged-*.jar` before using new APIs.

## Files
- Client UI: `src/main/java/com/artgreygod/topmanhunt/client/` (`ManhuntMainScreen`, `ManhuntHudRenderer`, `ClientOptionsScreen`, `ui/` toolkit).
- Settings layout/visibility: `config/SettingsLayout.java`; registry: `config/SettingsRegistry.java`.
- GUI feedback (key+args, `$setting:`/`$value:`/`$tr:` args): `server/GuiActionHandler.java`, resolved by `client/ui/GuiText.java`.
- Freeze logic: `server/ManhuntManager.java` (`shouldFreezeNonHandshakePlayer`, `enforceFrozenPlayers`, `holdVehicle`).

## Commands
- `./gradlew clean build` (43 tests) · smoke: `mkdir -p run && printf 'eula=true\n' > run/eula.txt && ./gradlew runServer -Dtop-manhunt.ciSmokeTest=true` → expect `SMOKE TEST PASSED`.
- Client screenshots: needs a temporary harness (deleted; not in repo). `runClient` works on this Mac.

## Open problems
- Freeze/vehicle fixes, lobby lockdown, teammate arrows and the spectator camera fix untested with real players (smoke test can't simulate input). New world was verified end to end on a local dedicated server.
- Tailscale README steps written from memory; menu names unverified.
- Narrator/JNA errors in client log on Apple Silicon are harmless (vanilla 1.16).
