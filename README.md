# TOP Manhunt

A Manhunt mod for **Minecraft 1.16.1 (Fabric)**. Runners try to beat the Ender Dragon while hunters track them down with a compass. The same jar goes on the host or server and on every player's game.

<p align="center">
  <img src="docs/screenshots/control-panel-teams.png" alt="TOP Manhunt control panel, Teams tab" width="49%">
  <img src="docs/screenshots/hud-paused.png" alt="In-game HUD with tracker, runner lives and alert banners" width="49%">
</p>

## Requirements

- **Minecraft:** `1.16.1`
- **Mod Loader:** Fabric Loader (`>= 0.11.0`, tested on `0.20.1`)
- **Fabric API:** `0.18.0+build.387-1.16.1`
- **Java:** Java 8 or newer (compiled to Java 8 bytecode)

---

## Installation (Friends & Server)

1. Download `top-manhunt-0.2.4.jar` from [Releases](../../releases) (or build with `./gradlew build`).
2. Install Fabric for **Minecraft 1.16.1** (recommended: Prism Launcher).
3. Place **both** into the `mods/` folder on the host/server **and every friend's client**:
   - `fabric-api-0.18.0+build.387-1.16.1.jar`
   - `top-manhunt-0.2.4.jar`
4. When someone joins, the mod checks their TOP Manhunt version. Anyone without the mod, or on a different version, is turned away with a message saying which version to install.

---

## Hosting With Friends

The recommended setup is **Open to LAN over [Tailscale](https://tailscale.com)**. Tailscale puts you and your friends on a small private network, so friends can join your LAN world as if they were in the same house. Traffic usually goes straight between computers instead of through a relay, which keeps connections stable. Tailscale is free for personal use.

> e4mc Retro used to be recommended here. In practice it disconnected players too often, so we don't recommend it any more.

### Option 1: Open to LAN over Tailscale (Recommended)

**Host, one-time setup**

1. Install Tailscale from <https://tailscale.com/download> and sign in.
2. Invite your friends. In the [Tailscale admin console](https://login.tailscale.com/admin/machines), open the **⋯** menu next to your computer, choose **Share…**, and send each friend the invite link. Sharing only your computer gives them access to that one machine, not the rest of your network.
3. Copy your Tailscale IP: click the Tailscale icon in the menu bar or system tray and copy **This device** (it starts with `100.`). It stays the same between sessions.

**Each friend, one-time setup**

1. Install Tailscale and sign in with their own account.
2. Open the host's invite link and accept it. The host's computer then appears in their Tailscale machine list.
3. Install Fabric 1.16.1, Fabric API and `top-manhunt` as described in [Installation](#installation-friends--server).

**Every session**

1. The host opens a fresh 1.16.1 world, presses `Esc` → **Open to LAN** → **Start LAN World**.
2. Chat shows `Local game hosted on port 12345`. The port changes every time you open to LAN, so share the new one each session.
3. Friends go to **Multiplayer** → **Direct Connection** and enter `<host Tailscale IP>:<port>`, e.g. `100.101.102.103:12345`.
4. The host is automatically **Main Host** and can open the control panel with `M`.

**If friends can't connect**

- Make sure Tailscale is running (connected) on both computers. Friends can check with `tailscale ping <host Tailscale IP>`.
- **Windows host:** Windows Firewall may block Minecraft on the Tailscale network. When Windows asks about Java, allow it on both **Private** and **Public** networks. If you already dismissed the prompt, go to *Windows Security → Firewall & network protection → Allow an app through firewall* and tick both boxes for every `Java(TM) Platform SE binary` / `javaw.exe` entry.
- **macOS host:** if macOS asks whether Java may accept incoming network connections, click **Allow**.
- Double-check the port. It is different every time the world is opened to LAN.
- Everyone needs the same `top-manhunt` version. A mismatched version is blocked at join with a message naming both versions.

### Option 2: Dedicated Fabric 1.16.1 Server

Use this when you want the server running without anyone playing on the host PC, or a fixed address (`<Tailscale IP>:25565`) that never changes between sessions.

1. Drop `fabric-api` and `top-manhunt` into the server's `mods/` directory and boot once.
2. Edit `config/top-manhunt/server.json`:
   - `mainHost`: Minecraft username of the Main Host (if left blank, op level `4` acts as fallback).
   - `handshakeTimeoutSeconds`: seconds before unverified clients are disconnected (default `5`).
3. Server operators (op level 2 or higher) start as **Co-Hosts** with every co-host permission. The Main Host can change or remove them.
4. To let friends in, either run Tailscale on the server machine and share it as in Option 1 (friends connect to `<server Tailscale IP>:25565`), or forward TCP port `25565` on your router.

> **Note on Aternos:** Aternos only accepts mods published on CurseForge/Modrinth, so it can't run this friends-only build. Use Open to LAN over Tailscale or your own dedicated Fabric server instead.

---

## Controls, GUI & HUD

- Press **`M`** (rebindable under *Controls -> TOP Manhunt*) or run `/manhunt gui` to open the **TOP Manhunt** control panel. It has six tabs: **Teams**, **Rules**, **Tracking & HUD**, **World**, **Presets** and **Hosts**.
  - **Main host & co-hosts** can edit settings (in the lobby), assign teams, accept join requests, manage presets and co-hosts, run the stronghold check, and control the match (**Start match**, **Pause/Resume**, **End match**, **Reset**). Between matches the main host also gets **New world** (see below). Destructive buttons ask you to click again to confirm.
  - **Everyone else** sees a read-only view and can ask to join a team (**Ask to run** / **Ask to hunt**) while in the lobby.
  - Hover over any setting to see what it does, its allowed range, and the matching `/manhunt settings set` key. Settings that only matter for another option (e.g. `Center X` with a *Fixed* center) are hidden until they apply.
- Press **HUD layout** to adjust your own HUD (saved per player in `config/top-manhunt-client.json`). Changes show live on screen:
  - Position: top right (default), top left, bottom left or bottom right
  - Size: `0.5×` – `2.0×`
  - Which elements to show (anything the host has turned off for everyone is greyed out)
- The **HUD** shows the match timer and state, a tracking compass with distance and dimension, each runner's lives as hearts, and the team lists. Runners also get a small arrow and distance next to every fellow runner, or the dimension they're in, so a spread-out team can regroup (host setting `hud.allowTeammateCompass`, on by default; hunters never receive these positions). Pause, countdown, head-start, time-limit and outside-border alerts appear as banners at the top of the screen (below any boss bar). In the top-right position the panel moves down out of the way of potion effect icons.
- **Between matches** (in the lobby, and after a match ends) the world is read-only: nobody can break, place, use or attack anything, pick up or drop items, or get hurt; mobs ignore players and hunger is paused. Players in Creative mode are exempt so a host can still build a lobby. Falling into the void still kills you, so nobody falls forever.
- **New world** (main host, between matches): disconnects everyone with a message after a 5-second warning and stops the server. While it shuts down, the mod deletes every dimension, all player data (inventories, advancements, stats) and the old dragon fight, and writes a new random seed into `level.dat`. Start the server again and it generates the new world and picks a new spawn. Teams, settings, hosts and presets are kept. On most server panels you have to press **Start** again unless auto-restart is on.
- **Switch spectator camera** keybind (unbound by default, or `/manhunt spectate locked|free`) switches between locked runner-following and free camera when `spectator.allowSecondaryMode` is `true`.

### Screenshots

| **Rules:** grouped settings with On/Off and option buttons | **World:** match center, border and stronghold check |
|---|---|
| ![Rules tab](docs/screenshots/control-panel-rules.png) | ![World tab](docs/screenshots/control-panel-world.png) |
| **Hosts:** co-hosts and their permissions | **Player view:** read-only during a live match |
| ![Hosts tab](docs/screenshots/control-panel-hosts.png) | ![Read-only view](docs/screenshots/control-panel-read-only.png) |
| **HUD layout:** live preview while you move and resize it | **HUD (runner):** head-start banner and nearest-hunter tracker |
| ![HUD layout screen](docs/screenshots/hud-layout.png) | ![Runner HUD during head start](docs/screenshots/hud-head-start.png) |

### Starter Presets

The first time the mod starts, it creates three starter presets in `config/top-manhunt/presets/`. It only does this if the folder doesn't exist yet, so presets you delete stay deleted.

- `Casual 3 Lives`: 3 runner lives, 30s head start, `SOFT` 10k border, spinning compass in other dimensions, auto-pause when a runner disconnects.
- `Sweaty 1 Life`: 1 runner life, 15s head start, `MANUAL` compass with `LAST_PORTAL`, `HARD` 10k border, runner lives hidden from hunters, disconnect penalty on.
- `Classic Unlimited`: 3 runner lives, 30s head start, border `OFF`, world spawn center, distance readout hidden.

Presets you save (in the **Presets** tab or with `/manhunt preset save <name>`) live on the machine running the server, so every world on it can use them.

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
| `/mh newworld confirm [seed]` | Main Host | Between matches: stops the server and replaces the world with a fresh one (random seed unless given) |
| `/mh settings list` / `get <key>` | Everyone | Inspects any of the 58 settings |
| `/mh settings set <key> <value>` | `changeSettings` | Updates a setting in `LOBBY` (`spectator.*`: Main Host only) |
| `/mh preset list\|save\|load\|delete <name>` | `changeSettings` (`list`: all) | Manages cross-world presets |
| `/mh border check` | Hosts | Checks Overworld/Nether border dimensions and stronghold distance |
| `/mh spectate locked\|free` | Spectators | Switches spectator mode when allowed |
| `/tc <message>` / `/gc <message>` | Players (unmuted) | Team-only chat / global chat override |

---

## Compatibility Notes

- **Plain Fabric (Open to LAN or dedicated server):** the main target. Requires Fabric Loader `>= 0.11.0` and Fabric API `0.18.0+build.387-1.16.1`.
- **SpeedrunPack Mods (`lithium`, `starlight`, `krypton`, `voyager`):**
  - TOP Manhunt doesn't use `@Overwrite`, so it never replaces a whole vanilla method.
  - Server hooks are targeted `@Inject` callbacks in `ServerPlayerEntity`, `LivingEntity`, `PlayerEntity`, `MobEntity` (mobs ignore lobby players), `ItemEntity` (no lobby pickups), `PlayerManager`, `ScreenHandler`, `HungerManager`, `EnderDragonEntity`, `EnderDragonFight`, `CompassItem` and `ServerPlayNetworkHandler`. There is also one `@Redirect` of `WorldBorder#addListener` inside `MinecraftServer#createWorlds`, which lets the Overworld, Nether and End have separate borders.
  - Two accessor mixins read private fields: `HungerManager` (server, used when resetting players) and `BossBarHud` (client only, keeps HUD banners below boss bars).
  - Conflicts with these performance and networking mods should be unlikely, but they haven't been tested together. Do a test run with SpeedrunPack before an event.
- **SpeedRunIGT:** the HUD panel defaults to the top-right corner (`hudCorner: TOP_RIGHT` in `config/top-manhunt-client.json`) so it doesn't cover a timer in the top left.

---

## Building & Testing

```bash
# Build jar and run all JUnit 5 tests (targeting Java 8 bytecode)
./gradlew clean build

# Run the dedicated-server automated boot & gameplay smoke test
mkdir -p run && printf 'eula=true\n' > run/eula.txt
./gradlew runServer -Dtop-manhunt.ciSmokeTest=true
```

GitHub Actions builds the jar and runs the JUnit tests and the dedicated-server smoke test on `ubuntu-latest` and `windows-latest` for every push to `main`. Pushing a `v*` tag also publishes a GitHub Release with the jar attached.
