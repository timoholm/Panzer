# Panzer — a drivable tank with a cannon for Paper

**English** | [Deutsch](README.de.md)

**Panzer** adds a vehicle to your Paper server: you spawn it, drive it with
WASD, and fire a cannon shell with a right-click. It is a **server-side plugin**,
so no client mod is needed — it also works with browser clients such as Eaglercraft.

## Features

- Drive with **WASD**, fire with **right-click** while holding the trigger item.
- The trigger item is moved into your **main hand automatically** when you spawn a tank.
- **Ammo with reload**: 5 shells by default, then a 10-second reload.
- Real explosions with configurable power and optional block damage.
- **Block model** (32 blocks): low hull with sloped front, tracks with side skirts,
  a **turret that turns with your view** and a long barrel with a muzzle brake.
- Action-bar HUD showing shells left and the reload countdown.
- Ownership: only the player who spawned a tank can ride and fire it.
- `/panzer selftest` verifies the installation without a second player.
- No client installation required.

## How it works

The tank is internally a **tamed, saddled horse** (gray, cannot jump, 60 health).
That is deliberate: riding a horse is vanilla input, so WASD steering works on every
client, including browser clients.

The visible tank is a **model of 32 block-display entities**: a low, long hull with a
sloped front plate, black tracks with side skirts, a turret and a long barrel. The
turret and barrel aim where you look (`turret-follows-look`), while the hull follows
the direction you drive.

Paper 26.2 has no attachment API for display entities, so the plugin teleports them
to the tank every tick and rotates them with its yaw. The horse itself is made
invisible while the model is on (`hide-horse`).

## Installation

1. Download `Panzer.jar` from the [latest release](../../releases/latest).
2. Stop the server.
3. Put the JAR into the server's `plugins/` folder.
4. Start the server.
5. Run in game:

```mcfunction
/panzer
```

That places a tank under you, mounts you and puts the trigger item into your main
hand (an existing one is taken from your inventory, otherwise you get a new one).

### Controls

| Input | Action |
|---|---|
| WASD | Drive the tank |
| Right-click with the trigger item (default: blaze rod) | Fire one shell |
| `E` / dismount | Leave the tank |
| F5 | Third-person view (recommended while driving) |

Shells explode on impact, or in mid-air after `shell-timeout-seconds`.

### Verifying the installation

```mcfunction
/panzer selftest
```

Expected output (the plugin's messages are German):

```text
PASS Panzer wird gesetzt (Pferd mit Sattel)
PASS Panzer-Leben ist 60.0
PASS Munition startet voll (5)
PASS Schuss wird als Projektil mit Marker erzeugt
PASS Explosion wirkt auf Bloecke (break-blocks=true)
PASS Block-Modell wird gebaut (32 Bloecke)
PASS Block-Modell sitzt am Panzer
PASS Panzer wird sauber entfernt
Selftest erfolgreich.
```

## Commands

| Command | Description |
|---|---|
| `/panzer` | Spawns a tank and mounts you. |
| `/panzer place` | Spawns a tank next to you without mounting. |
| `/panzer remove` | Removes your own tanks (all tanks with `panzer.admin`). |
| `/panzer reload` | Reloads `config.yml`. |
| `/panzer info` | Shows the current configuration. |
| `/panzer selftest` | Checks spawn, ammo, projectile and explosion. |

Aliases: `/tank`, `/panzerkampfwagen`

## Permissions

| Permission | Default | Description |
|---|---|---|
| `panzer.use` | all players | May spawn and operate an own tank. |
| `panzer.admin` | op | May reload the config, run the selftest and remove other players' tanks. |

## Configuration

After the first start, `plugins/Panzer/config.yml` is created.

```yaml
fire-item: BLAZE_ROD
ammo: 5
reload-seconds: 10
cooldown-ticks: 20
explosion-power: 2.5
break-blocks: true
self-damage: false
tank-health: 60
tank-speed: 0.2
shell-speed: 2.0
shell-timeout-seconds: 6
visuals: true
hide-horse: true
turret-follows-look: true
visual-blocks:
  hull: LIGHT_GRAY_CONCRETE
  track: BLACK_CONCRETE
  turret: LIGHT_GRAY_CONCRETE
  barrel: GRAY_CONCRETE
debug: false
```

### fire-item

Any material name. Right-clicking it while riding fires a shell. The plugin gives
you one automatically when you spawn a tank and have none.

### ammo / reload-seconds / cooldown-ticks

`ammo` shells per tank, then `reload-seconds` of reloading. `cooldown-ticks` is the
minimum delay between shots (20 = 1 second).

### explosion-power / break-blocks

`explosion-power` is on the TNT scale (TNT = 4.0). With `break-blocks: false` the
cannon hurts entities but leaves the terrain intact — recommended if you have
buildings you want to keep.

### self-damage

- `false` (default): the driver and the tank are not hurt by their own shell.
- `true`: everyone near the impact takes damage.

### tank-health / tank-speed

A normal horse has 15 health and a speed of about 0.20–0.33. The defaults are 60
health and speed 0.2, so the tank is slower and much tougher than a horse.

### shell-speed / shell-timeout-seconds

Flight speed of the shell in blocks per tick, and how long it flies before it
explodes in the air.

### visuals / hide-horse / turret-follows-look / visual-blocks

`visuals: true` builds the tank out of 32 block-display entities. Set it to `false`
if your client does not render display entities, or if you prefer the plain horse.
`hide-horse: true` makes the horse underneath invisible — turn it off if the model
and the horse look wrong together. With `turret-follows-look: true` the turret and
barrel point where you look; with `false` they always face forward. `visual-blocks`
takes any material name per part (`hull`, `track`, `turret`, `barrel`) — concrete
looks best because it has no texture noise.

### debug

`true` writes every shot and destruction to `logs/latest.log`.

## Building from source

Requirements: Java 21 or newer and the Paper API (easiest: the server's `libraries` folder).

```bash
./build.sh /path/to/server/libraries
```

Windows PowerShell:

```powershell
.\build.ps1 -Jars C:\path\to\libraries
```

The result is `dist/Panzer.jar`. The name is taken from `plugin.yml`, so the build
scripts work for other plugins too.

## Project structure

```text
Panzer/
├── README.md
├── README.de.md
├── LICENSE
├── build.sh
├── build.ps1
└── src/main/
    ├── java/dev/timoholm/panzer/
    │   └── PanzerPlugin.java
    └── resources/
        ├── plugin.yml
        └── config.yml
```

The built `dist/Panzer.jar` is not part of the repository — it is published as a release asset.

## Troubleshooting

### The tank does not move

- You have to be **riding** it; `/panzer` mounts you automatically.
- The tank is a horse: it walks and gallops, it cannot jump (`setJumpStrength(0)`).
- Someone else's tank refuses riders — that is the ownership check.

### Right-click does not fire

- The trigger item must be in your **main hand** (default: blaze rod).
- You must be the owner of the tank.
- Check the action bar: while it shows a reload countdown, the cannon is empty.

### Several tanks are standing around

`/panzer` always removes your previous tank first, so you get exactly one. Tanks are
also removed when you log out or when they are destroyed.

### The model does not show

- Your client has to support display entities (Minecraft 1.17.1 and newer). Old
  browser builds may not — then set `visuals: false` and run `/panzer reload`.
- The model is rebuilt automatically when a tank is created; after a config change
  you have to spawn a new tank.

### The terrain gets wrecked

Set `break-blocks: false` and run `/panzer reload`.

### The tank died

The tank is removed and you get a message. Spawn a new one with `/panzer`.

## License

MIT — see [LICENSE](LICENSE).
