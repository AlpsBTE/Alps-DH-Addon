<!--suppress HtmlDeprecatedAttribute -->
<br />

<p align="Center">
  <img src="src/main/resources/assets/stacked-horizons/icon.png" width="160" alt="Stacked Horizons Logo" />
</p>

<h1 align="Center">Stacked Horizons (DH Addon)</h1>

<p align="Center"><strong>Stacked Horizons</strong> is a client-side Fabric addon for <a href="https://modrinth.com/mod/distanthorizons">Distant Horizons</a> made especially for the <a href="https://alps-bte.com/">Alps BTE</a> Build the Earth network. Not an official Distant Horizons project.</p>

<p align="Center">
    <a href="https://github.com/BuildTheEarth"><img src="https://img.shields.io/badge/project-community-orange.svg?colorA=3c3c3c&label=BuildTheEarth" alt="BuildTheEarth"></a>
    <a href="https://discord.com/invite/vgkspay"><img src="https://img.shields.io/discord/696795397376442440?label=discord" alt="discord"></a>
    <a href="COPYING.LESSER"><img src="https://img.shields.io/badge/license-LGPL--3.0-blue" alt="license"></a>
</p>

The Alps are taller than Minecraft's build height, so the network splits the terrain into several worlds stacked on top of each other. Without this addon, Distant Horizons only shows the world you are standing in, so from a summit in the upper world the valleys below are missing. With the addon, every layer of a stack shows up as one continuous horizon.

![View up a valley: without the addon the mountains are cut off flat, with it the snowy summits from the world above are visible](docs/images/comparison-dh-addon-peaks.gif)

> [!IMPORTANT]
> The addon needs the [Alps fork of the DHSupport server plugin](https://github.com/AlpsBTE/Alps-Distant-Horizons), which sends the stack information over its own protocol channel. In singleplayer and on other servers DH works as usual, so the addon can stay installed everywhere.

## How it works

The server decides everything. The addon announces what this client can do, the plugin answers with the stacks it serves and the features it enables for each one, and the addon switches those on only while the player is in a layer of that stack.

<ul>
  <li><strong>Combined LODs</strong>: keeps the server's combined LODs for the whole stack, so they aren't overwritten by single-world LODs built from loaded chunks.</li>
  <li><strong>Stack culling</strong>: peaks from other layers stay visible even when only their tops are in view.</li>
  <li><strong>Near LODs</strong>: LODs from the neighbouring layer can render close to the camera.</li>
  <li><strong>Stack window</strong>: places every layer in one shared height range, so you can see the layer below from the layer above.</li>
  <li><strong>Extended height</strong>: stacks taller than 4095 blocks render completely, up to 8191 blocks, so summits aren't cut off.</li>
</ul>

Extended height gives LOD heights a 13th bit, stored in otherwise unused bits of DH's data point ([protocol section 8](docs/addon-channel-protocol.md#8-data-point-layout-with-extended_height)). Everything below 4096 blocks keeps exactly DH's layout, so existing local LODs stay valid. To use DH's own layout instead, start the game with `-Dstackedhorizons.extendedHeight=false`; extended-height stacks then show per-world LODs.

## Requirements

| | Version |
|---|---|
| Minecraft | 26.3 |
| Fabric Loader | 0.19.5 or newer |
| Fabric API | `fabric-command-api-v2` and `fabric-networking-api-v1` (both included in DH's jar) |
| Distant Horizons | 3.5.0 (works back to 3.4.0) |
| Java | 25 |
| Server | [Alps-Distant-Horizons](https://github.com/AlpsBTE/Alps-Distant-Horizons) 0.15.0-alps.5 or newer |

## Installation

Put the addon's jar into your `mods` folder next to Distant Horizons, then join a server that runs the plugin. `/dhaddon` shows whether the server supports the addon.

## Commands

<ul>
  <li><code>/dhaddon</code>: Status: server connection, current layer, active features</li>
  <li><code>/dhaddon stacks</code>: Lists all world stacks the server announced</li>
  <li><code>/dhaddon debug</code>: Detailed diagnostics for bug reports</li>
  <li><code>/dhaddon reconnect</code>: Repeats the handshake with the server</li>
  <li><code>/dhaddon rebuild</code>: Rebuilds Distant Horizons render buffers from local data</li>
</ul>

## Building

```
./gradlew build       # jar in build/libs/, runs the unit tests
./gradlew test        # unit tests, plus compatibility checks against the DH jar
./gradlew runClient   # dev client with DH 3.5.0, game dir in run/
```

### Layout

```
src/main/java/com/alpsbte/dhaddon/
  StackedHorizons.java  entrypoint
  session/              server handshake and stack session
  feature/              near LODs, stack culling
  command/              /dhaddon
  net/                  wire format and codec
  compat/               startup checks, feature bits
  mixin/                hooks into Distant Horizons
```

### Protocol

The addon and the server plugin share no code. Both follow [`docs/addon-channel-protocol.md`](docs/addon-channel-protocol.md), which defines the channel's messages, encoding, features and versioning.

## Issues

Report bugs on the [issue tracker](https://github.com/AlpsBTE/Stacked-Horizons/issues). Include the output of `/dhaddon debug`.

## License

[GNU LGPL v3.0](COPYING.LESSER) (it builds on the [GNU GPL v3.0](COPYING)), the same license as Distant Horizons. The icon is original artwork for this addon; it does not use the Distant Horizons logos.
