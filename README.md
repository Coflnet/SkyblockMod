# SkyblockModFabric

SkyblockModFabric is a Hypixel SkyBlock mod for Minecraft Fabric (1.21.5+).
It provides in-game access to [sky.coflnet.com](https://sky.coflnet.com) auction house and bazaar data.

For the Forge edition, see [Coflnet/SkyblockmodForge](https://github.com/Coflnet/SkyblockmodForge) it used to be just SkyBlockmod but after hypixel moved Skyblock to 1.21.+ this is now switched.

Current version: **2.0.5** | [Releases](https://github.com/Coflnet/SkyblockModFabric/releases)

## License

[GNU AGPL-3.0](LICENSE)

## Compatibility

Earlier Minecraft versions were tested with the following mods as of 2026-06-01; this is not a 26.3 compatibility guarantee:

| Mod | Version | Status |
| --- | --- | --- |
| [SkyHanni](https://github.com/hannibal002/SkyHanni) | 6.0.0 | Compatible |
| [Sodium](https://modrinth.com/mod/sodium) | 0.8.12 | Compatible |
| [Iris Shaders](https://modrinth.com/mod/iris) | 1.7.3+1.21 | Compatible |
| [Essential](https://essential.gg/versions) | 1.3.10.9 | Compatible |
| [YACL](https://modrinth.com/mod/yacl) | 3.9.4+26.2 | Optional — required for the in-game settings GUI |
| [Text Tunnels](https://modrinth.com/mod/text-tunnels) | 1.3.3 | Optional — supported for own SkyCofl text channel |

Compatibility may change with future updates of any of these mods.

## Installation

1. Download the latest JAR from [Releases](https://github.com/Coflnet/SkyblockModFabric/releases)
2. Place it in `.minecraft/mods`
3. Launch Minecraft with Fabric Loader

Alternatively find it on CurseForge or Modrinth directly or in Prism Launcher.

For local development, build and install with:

```sh
./gradlew installMod -PmodsDir=/path/to/minecraft/mods
```

This replaces the jar atomically. Copying over a jar while Minecraft is running can break
resource loading, including the zero-width Text Tunnels marker font, with `invalid LOC header`.
Restart Minecraft after installing to load the new build.

Requirements for `main`:

- Minecraft 26.3 (use the `26.2` branch for Minecraft 26.2)
- Java 25+
- Fabric Loader 0.19.5+
- Fabric API 0.160.6+26.3
- Optional settings GUI: YACL 3.9.6+26.3-fabric. Its release metadata lists snapshots, but its Minecraft dependency accepts 26.3.

## Usage

Run `/cofl` in-game to open settings. See [sky.coflnet.com](https://sky.coflnet.com/wiki) for documentation.

### Info displays

Up to 3 permanent, backend-updatable HUD panels ("info displays") can be shown at all times in-game — for
example a running list of flips, bazaar margins, or connection status. Each one can be moved, rescaled, and
given its own background/text transparency.

**Transport:** the backend sends an `infoDisplay` message over the existing websocket connection.
The envelope is `{"type":"infoDisplay","data":"<JSON payload>"}`; `data` is a JSON-encoded string,
as with other protocol messages. The client validates the payload and updates the HUD on the render thread.
CoflSkyCore dispatches this message through its regular command event; no protocol mixin is needed.
The websocket/protocol code (formerly the CoflSkyCore library) lives in `src/client/java/CoflCore` and ships in the mod jar.
`/cofl display <json>` remains available for local testing.

With SkyModCommands, `/cofl test display` sends a test panel to slot 1 for 60 seconds;
`/cofl test display clear` clears it through the same protocol.

**Bazaar orders (2.0.0):** placing a buy order or sell offer introduces the order display.


Click **Disable display**, or run `/cofl set modhideBazaarOrderDisplay true`, to save a preference
that hides slot 2's Bazaar content and suppresses its tutorial. Set it to `false` to re-enable.

**JSON payload shape:**

```json
{
  "id": 1,
  "title": "§6Flips",
  "lines": [
    "§aplain colored line",
    {"text": "clickable line", "hover": "shown on hover", "onClick": "suggest:/viewauction abc"}
  ],
  "ttl": 30,
  "clear": false
}
```

- `id` (required): which display slot, `1`-`3`.
- `title` (optional): a single header line.
- `lines` (optional): up to 30 entries, each either a plain string or an object with `text`/`hover`/`onClick`
  (mirroring the existing chat `TextElement` format). `onClick` supports `http(s)://` URLs, `suggest:`,
  `copy:`, or is otherwise run as a command. Each line is capped to 200 characters.
- `ttl` (optional): seconds until the content expires and the display goes blank again. Omitted or `0` means
  it stays until replaced or cleared.
- `clear` (optional): `true` clears that display instead of setting content.

**Commands:**

To use a display line's click action, open chat with **T**, then left-click the text.
Hover over a line while chat is open to show its `hover` tooltip, including on lines without a click action.
The layout editor uses clicks for selecting and dragging, rather than running actions.

- `/cofl displays` — opens the layout editor.
- `/cofl display <json>` — pushes a payload (same shape as above).
- `/cofl display clear [id]` — clears one display, or all three if `id` is omitted.
- `/cofl display demo` — fills all three with sample content, for trying out the editor.
- `/cofl display help` — prints the JSON shape and controls in chat.

**Editor controls** (`/cofl displays`, or "Edit display layout" in `/cofl` → SkyCofl settings): left-click a
display to select it, left-drag to move it; mouse wheel over a display rescales it, Shift+wheel adjusts its
background transparency, Ctrl+wheel its text transparency; arrow keys nudge the selected display by 1px
(Shift: 10px); `H` toggles it enabled, `R` resets it to defaults, `Escape` closes the editor. Positions are
saved as fractions of the screen, so they hold up across resolution and GUI-scale changes.

"Permanent" means the displays stay up while a container/other GUI is open too, not just with nothing (or
chat) open — toggle this with "Show info displays while a GUI is open" in `/cofl` → SkyCofl settings.

## Recent sales

Hover an auction item and press **H** (or hold it with no screen open) to see its recent sales in game.
`/cofl sales [item]` opens the same overlay with a search. Switch between sold, expired and all auctions and
add the filters of the website. **[Recent sales]** next to item links in chat and the website hotkey open it too.
Click a sale to view the auction on the website. Rebind H under Controls → SkyCofl keys.

`/cofl ah <search>` searches all active auctions with a text such as `hyp sharp 7`, like the auction explorer on the
website. Every part of the text becomes a filter that can be changed or removed. Click an auction to open it in game.

## Readable Bazaar charts

Native Bazaar price and volume graph tooltips are drawn as labelled charts using only the samples
already supplied by Hypixel. Unknown graph formats retain the original tooltip. Hold **Shift** to
inspect the original text plot, or disable **Readable Bazaar charts** in `/cofl` → SkyCofl settings.

Hover a Bazaar-tradeable item in your inventory or a container and press **G** to open its
history. Non-Bazaar or unresolved items leave the key alone. No Booster Cookie or Hypixel API key
is needed. Choose **1h**, **24h**, **7d** or **31d**, select prices or volumes, and use **Compare**
to overlay the other side. Hover for exact local timestamps and values; right-click or scroll to
zoom. Single-enchantment books retain their level. Rebind G under Controls → SkyCofl keys;
existing Cofl bindings take precedence.

Buy/sell prices, instant activity, and outstanding orders are paired in three columns. History
uses thin lines between adjacent observations, without averaging away real drops or joining
across missing sections. This avoids switching between thick streaks and isolated dots when
recovered sections contain more detailed samples.

The screen uses the same public Cofl history as the website: prices, outstanding buy/sell orders
and rolling seven-day trade counters. The instant-volume buttons keep their short names;
their footer and hover help explain that
each value is Hypixel's preceding seven days of trades plus open orders. The range buttons
change the dates shown, not the definition of that value. Exact fills within the selected
chart interval cannot be calculated from those totals alone. Exact fill counts and historical
coins moved are not exposed by this endpoint. The native-menu tooltip rendering still supports
all eight server-provided graph types.

An hourly cached product catalog resolves the hotkey locally. Histories load on demand with gzip
compression; graph-type changes and zoom reuse the loaded samples. Missing sections in all four
ranges are recovered using bounded, progressively finer public history requests. The selected dates
stay fixed instead of following a stale last sample; remaining gaps are labelled **History incomplete**.
Complete histories need no extra requests. Recovery is limited to 20 requests, three at a time, and
recovered charts refresh within five minutes. Switching back can show the cached chart while refreshing. Native tooltip charts
still use the rounded server samples; their left/right-click span and zoom controls are unchanged.

## Links

- [Releases](https://github.com/Coflnet/SkyblockModFabric/releases)
- [Issue Tracker](https://github.com/Coflnet/SkyblockModFabric/issues)
