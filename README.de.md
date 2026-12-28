# Panzer — ein fahrbarer Panzer mit Kanone für Paper

[English](README.md) | **Deutsch**

**Panzer** fügt deinem Paper-Server ein Fahrzeug hinzu: Du setzt es, fährst mit WASD
und feuerst eine Granate per Rechtsklick. Es ist ein **serverseitiges Plugin**, es
wird also kein Client-Mod benötigt — es funktioniert damit auch mit Browser-Clients
wie Eaglercraft.

## Funktionen

- Fahren mit **WASD**, Feuern per **Rechtsklick** mit dem Zünder in der Hand.
- Der Zünder wandert beim Setzen **automatisch in die Haupt Hand**.
- **Munition mit Nachladen**: standardmäßig 5 Schuss, danach 10 Sekunden Nachladen.
- Echte Explosionen mit einstellbarer Stärke und optionalem Blockschaaden.
- **Block-Modell** (32 Bloecke): flache Wanne mit schiefer Front, Ketten mit
  Seitenschoerzen, ein **Turm, der sich mit deinem Blick dreht**, und ein langes Rohr.
- Actionbar-Leiste mit Restmunition und Nachlade-Timer.
- Eigentum: Nur wer den Panzer gesetzt hat, darf ihn fahren und abfeuern.
- `/panzer selftest` prüft die Installation ohne zweiten Spieler.
- Keine Client-Installation nötig.

## Wie es funktioniert

Der Panzer ist intern ein **gezähmtes, gesatteltes Pferd** (grau, kann nicht springen,
60 Leben). Das ist Absicht: Das Reiten eines Pferds ist Vanilla-Eingabe, deshalb
funktioniert die WASD-Steuerung auf jedem Client — auch im Browser.

Sichtbar ist ein **Modell aus 32 Block-Display-Entitäten**: eine flache, lange Wanne
mit schiefer Frontplatte, schwarze Ketten mit Seitenschürzen, Turm und langes Rohr.
Turm und Rohr zielen dorthin, wohin du schaust (`turret-follows-look`), die Wanne folgt
der Fahrtrichtung.

Paper 26.2 hat keine Anbindungs-API für Display-Entitäten, deshalb teleportiert das
Plugin die Bloecke jeden Tick auf den Panzer und dreht sie mit dessen Blickrichtung.
Das Pferd selbst wird unsichtbar, solange das Modell an ist (`hide-horse`).

## Installation

1. `Panzer.jar` aus dem [aktuellen Release](../../releases/latest) herunterladen.
2. Den Server stoppen.
3. Die JAR-Datei in den Ordner `plugins/` des Servers legen.
4. Den Server starten.
5. Im Spiel ausführen:

```mcfunction
/panzer
```

Das setzt einen Panzer unter dich, lässt dich aufsteigen und legt den Zünder in die
Haupt Hand (vorhandene Zünder werden aus dem Inventar geholt, sonst bekommst du einen
neuen).

### Steuerung

| Eingabe | Wirkung |
|---|---|
| WASD | Panzer fahren |
| Rechtsklick mit Zünder (Standard: Blaze-Stab) | eine Granate feuern |
| `E` / Absteigen | Panzer verlassen |
| F5 | Außenansicht (zum Fahren zu empfehlen) |

Granaten explodieren beim Aufprall — oder nach `shell-timeout-seconds` in der Luft.

### Installation prüfen

```mcfunction
/panzer selftest
```

Erwartete Ausgabe:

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

## Befehle

| Befehl | Beschreibung |
|---|---|
| `/panzer` | Setzt einen Panzer und lässt dich aufsteigen. |
| `/panzer place` | Setzt einen Panzer neben dich, ohne aufzusteigen. |
| `/panzer remove` | Entfernt eigene Panzer (mit `panzer.admin` alle). |
| `/panzer reload` | Lädt `config.yml` neu. |
| `/panzer info` | Zeigt die aktuelle Konfiguration. |
| `/panzer selftest` | Prüft Setzen, Munition, Projektil und Explosion. |

Aliases: `/tank`, `/panzerkampfwagen`

## Berechtigungen

| Berechtigung | Standard | Beschreibung |
|---|---|---|
| `panzer.use` | alle Spieler | Darf einen eigenen Panzer setzen und bedienen. |
| `panzer.admin` | OP | Darf neu laden, den Selftest ausführen und fremde Panzer entfernen. |

## Konfiguration

Nach dem ersten Start wird `plugins/Panzer/config.yml` erstellt.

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

Beliebiger Materialname. Rechtsklick damit beim Reiten feuert eine Granate. Das
Plugin gibt dir automatisch einen dazu, wenn du einen Panzer setzt und keinen hast.

### ammo / reload-seconds / cooldown-ticks

`ammo` Schuss pro Panzer, danach `reload-seconds` Sekunden Nachladen.
`cooldown-ticks` ist der Mindestabstand zwischen zwei Schüssen (20 = 1 Sekunde).

### explosion-power / break-blocks

`explosion-power` auf TNT-Skala (TNT = 4.0). Mit `break-blocks: false` macht die
Kanone Schaden an Zielen, lässt aber die Landschaft heil — zu empfehlen, wenn du
Bauwerke erhalten willst.

### self-damage

- `false` (Standard): Fahrer und Panzer werden durch den eigenen Schuss nicht verletzt.
- `true`: alle in der Nähe des Einschlags nehmen Schaden.

### tank-health / tank-speed

Ein normales Pferd hat 15 Leben und eine Geschwindigkeit von etwa 0.20–0.33.
Standard sind 60 Leben und Tempo 0.2 — der Panzer ist also langsamer und deutlich
zäher als ein Pferd.

### shell-speed / shell-timeout-seconds

Fluggeschwindigkeit der Granate in Blöcken pro Tick und wie lange sie fliegt, bevor
sie in der Luft explodiert.

### visuals / hide-horse / turret-follows-look / visual-blocks

Mit `visuals: true` besteht der Panzer aus 32 Block-Display-Entitäten. Auf `false`
setzen, wenn dein Client keine Display-Entitäten anzeigt oder dir das nackte Pferd
lieber ist. `hide-horse: true` macht das Pferd unter dem Modell unsichtbar — wenn
Modell und Pferd zusammen komisch aussehen, hier abschalten. Mit
`turret-follows-look: true` zeigen Turm und Rohr dorthin, wohin du schaust; mit
`false` zeigen sie immer nach vorn. `visual-blocks` nimmt beliebige Materialnamen pro
Bauteil (`hull`, `track`, `turret`, `barrel`) — Beton sieht am besten aus, weil es
keine Textur-Unruhe hat.

### debug

`true` schreibt jeden Schuss und jede Zerstörung nach `logs/latest.log`.

## Von Quellcode bauen

Voraussetzungen: Java 21 oder neuer und die Paper-API (am einfachsten der
`libraries`-Ordner des Servers).

```bash
./build.sh /pfad/zum/server/libraries
```

Windows PowerShell:

```powershell
.\build.ps1 -Jars C:\pfad\zum\libraries
```

Das Ergebnis ist `dist/Panzer.jar`. Der Name kommt aus `plugin.yml`, die
Build-Skripte funktionieren also auch für andere Plugins.

## Projektstruktur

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

Die gebaute `dist/Panzer.jar` liegt nicht im Repository — sie wird als
Release-Asset veröffentlicht.

## Fehlerbehebung

### Der Panzer bewegt sich nicht

- Du musst **drauf sitzen**; `/panzer` macht das automatisch.
- Der Panzer ist ein Pferd: er geht und galoppiert, springen kann er nicht.
- Fremde Panzer lassen keine Mitfahrer zu — das ist die Eigentumsprüfung.

### Rechtsklick feuert nicht

- Der Zünder muss in der **Haupt Hand** sein (Standard: Blaze-Stab).
- Du musst der Eigentümer des Panzers sein.
- Schau auf die Actionbar: läuft dort der Nachlade-Timer, ist die Kanone leer.

### Es stehen mehrere Panzer herum

`/panzer` entfernt vorher immer deinen alten Panzer, du hast also genau einen. Beim
Ausloggen oder wenn ein Panzer zerstört wird, verschwindet er ebenfalls.

### Das Modell ist nicht zu sehen

- Dein Client muss Display-Entitäten können (Minecraft 1.17.1 und neuer). Ältere
  Browser-Builds tun es manchmal nicht — dann `visuals: false` und `/panzer reload`.
- Das Modell entsteht beim Setzen eines Panzers neu; nach einer Config-Änderung also
  einen neuen Panzer setzen.

### Die Landschaft wird zerlegt

`break-blocks: false` setzen und `/panzer reload` ausführen.

### Der Panzer wurde zerstört

Er wird entfernt und du bekommst eine Meldung. Mit `/panzer` setzt du einen neuen.

## Lizenz

MIT — siehe [LICENSE](LICENSE).
