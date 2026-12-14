# TOP Manhunt

A customizable **Minecraft 1.16.1 Fabric** Manhunt mod built around a single mod JAR for the host/server and every client.

## Requirements

- **Minecraft:** `1.16.1`
- **Mod Loader:** Fabric Loader (`>= 0.11.0`, tested on `0.20.1`)
- **Required Dependency:** Fabric API (`0.18.0+build.387-1.16.1`)
- **Java:** Java 8 or newer (compiled to Java 8 bytecode)

---

## Installation (Friends & Server)

1. Download `top-manhunt-0.1.0.jar` from [Releases](../../releases) (or build with `./gradlew build`).
2. Install Fabric for **Minecraft 1.16.1** (recommended: Prism Launcher).
3. Place **both** into the `mods/` folder on the host/server **and every friend's client**:
   - `fabric-api-0.18.0+build.387-1.16.1.jar`
   - `top-manhunt-0.1.0.jar`
4. Every joining client automatically performs a version handshake and must match the server's TOP Manhunt version.

---

## Hosting With Friends

### Option 1: Open to LAN + e4mc Retro (Recommended)

1. On the host machine (matching MC `1.16.1` + Fabric API + `top-manhunt`), also install **e4mc Retro** (`e4mc Retro Fabric` for `1.16.x`, available on Modrinth at `https://modrinth.com/mod/e4mc-retro`).
2. Friends only need `fabric-api` and `top-manhunt` (they do **not** need e4mc installed).
3. Create a fresh 1.16.1 world, press `Esc` -> **Open to LAN**, and share the generated address from chat with your friends.
4. The LAN host is automatically **Main Host**.

### Option 2: Dedicated Fabric 1.16.1 Server

1. Drop `fabric-api` and `top-manhunt` into the server's `mods/` directory and boot once.
2. Edit `config/top-manhunt/server.json`:
   - `mainHost`: Minecraft username of the Main Host (if left blank, op level `4` acts as fallback).
   - `handshakeTimeoutSeconds`: seconds before unverified clients are disconnected (default `5`).
3. Vanilla operators (level `>= 2`) automatically start as **Co-Hosts** with default permissions unless customized or removed by the Main Host.

> **Note on Aternos:** Aternos restricts custom `.jar` uploads to mods published on CurseForge/Modrinth; dedicated Fabric servers or Open to LAN + e4mc Retro are the supported hosting paths for friends-only builds.

---

## Controls, GUI & HUD

- Press **`M`** (rebindable under *Controls -> TOP Manhunt*) or run `/manhunt gui` to open the **TOP Manhunt** control panel:
  - **Main Host & Co-Hosts** can edit settings (while in `LOBBY`), manage teams/requests/presets, run the stronghold check, and control match flow (`Start`, `Pause`, `Resume`, `End`, `Reset`).
  - **Viewers** see a read-only panel, can request a team (`Runner` / `Hunter`) in `LOBBY`, and can open **HUD Options**.
- Press **HUD Options** (stored locally per player in `config/top-manhunt-client.json`) to set:
  - HUD corner (`TOP_RIGHT` default, `TOP_LEFT`, `BOTTOM_LEFT`, `BOTTOM_RIGHT`)
  - HUD scale (`0.5x` – `2.0x`)
  - Individual visibility toggles (constrained by host-side `hud.allow*` rules)
- **Toggle Spectator Camera Mode** keybind (unbound by default, or `/manhunt spectate locked|free`) switches between locked runner-following and free camera when `spectator.allowSecondaryMode` is `true`.

### Starter Presets

On first server/world boot, 3 starter presets are seeded into `config/top-manhunt/presets/`:
- `Casual 3 Lives` — 3 runner lives, 30s head start, `SOFT` 10k border, spin cross-dimension compass, auto-pause on runner disconnect.
- `Sweaty 1 Life` — 1 runner life, 15s head start, `MANUAL` compass with `LAST_PORTAL`, `HARD` 10k border, runner lives hidden from hunters, disconnect penalty enabled.
- `Classic Unlimited` — 3 runner lives, 30s head start, border `OFF`, world spawn center, distance readout hidden.

Custom presets saved via GUI or `/manhunt preset save <name>` are shared across all worlds on that server/client.

---

## Commands (`/manhunt` or `/mh`)

| Command | Who | Description |
|---|---|---|
| `/mh gui` | Everyone | Opens the TOP Manhunt screen |
| `/mh status` | Everyone | Shows match state, elapsed time, teams, world border, pause/offline info |
| `/mh team set <player> runner\|hunter\|spectator` | `assignTeams` | Assigns a player (mid-match: `spectator -> hunter` only) |
| `/mh team randomize [runnerCount]` | `assignTeams` | Randomly assigns runners/hunters in `LOBBY` |
| `/mh team exclude <player> true\|false` | `assignTeams` | Excludes a player from team randomization |
| `/mh team request runner\|hunter` | Everyone (`LOBBY`) | Requests a team |
| `/mh team requests` / `/mh team accept <player>` | `assignTeams` | Views or approves pending team requests |
| `/mh team list` | Everyone | Lists runners, hunters, and online spectators |
| `/mh start` | `startMatch` | Runs stronghold/safe-spawn checks and starts the match |
| `/mh pause` / `/mh resume` | `pauseResume` | Freezes players, hunger, containers, and timers / resumes with countdown |
| `/mh end` | Main Host | Ends an active match early (no winner) |
| `/mh reset [confirm]` | `reset` | Resets state and restores vanilla borders/spawn back to `LOBBY` |
| `/mh settings list` / `get <key>` | Everyone | Inspects any of the 57 settings |
| `/mh settings set <key> <value>` | `changeSettings` | Updates a setting in `LOBBY` (`spectator.*`: Main Host only) |
| `/mh preset list\|save\|load\|delete <name>` | `changeSettings` (`list`: all) | Manages cross-world presets |
| `/mh border check` | Hosts | Checks Overworld/Nether border dimensions and stronghold distance |
| `/mh spectate locked\|free` | Spectators | Switches spectator mode when allowed |
| `/tc <message>` / `/gc <message>` | Players (unmuted) | Team-only chat / global chat override |

---

## Compatibility Notes

- **Plain Fabric + e4mc Retro:** Target primary setup (`fabricloader >= 0.11.0`, `fabric-api 0.18.0+build.387-1.16.1`).
- **SpeedrunPack Mods (`lithium`, `starlight`, `krypton`, `voyager`):**
  - TOP Manhunt uses zero `@Overwrite` mixins.
  - All server hooks use targeted `@Inject` callbacks (`ServerPlayerEntity`, `LivingEntity`, `PlayerEntity`, `PlayerManager`, `ScreenHandler`, `HungerManager`, `EnderDragonEntity`, `EnderDragonFight`, `CompassItem`, `ServerPlayNetworkHandler`) plus a single `WorldBorder#addListener` `@Redirect` inside `MinecraftServer#createWorlds` to decouple Overworld/Nether/End borders, avoiding invasive full-method replacements (inferred low conflict risk with performance/networking mods; playtest together alongside SpeedrunPack before events).
- **SpeedRunIGT:** The HUD panel defaults to `TOP_RIGHT` (`clientConfig.hudCorner`) so top-left speedrun timers remain unobstructed.

---

## Building & Testing

```bash
# Build jar and run all JUnit 5 tests (targeting Java 8 bytecode)
./gradlew clean build

# Run the dedicated-server automated boot & gameplay smoke test
mkdir -p run && printf 'eula=true\n' > run/eula.txt
./gradlew runServer -Dtop-manhunt.ciSmokeTest=true
```

GitHub Actions builds the mod JAR and executes both JUnit tests and the dedicated-server smoke test on `ubuntu-latest` and `windows-latest` on every push to `main`. Tagged commits (`v*`) attach the built JAR to a GitHub Release.
