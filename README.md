<!--suppress HtmlDeprecatedAttribute -->
<br />

<p align="Center">
  <img src="src/main/resources/assets/alps-dh-addon/icon.png" width="160" alt="Alps DH Addon Logo" />
</p>

<h1 align="Center">Distant Horizons Addon (for Alps BTE)</h1>

<p align="Center">
  <b>Renders vertically stacked worlds as one continuous horizon in Distant Horizons.</b>
  <br/><br/>
</p>

<p align="Center">
    <a href="https://github.com/BuildTheEarth"><img src="https://img.shields.io/badge/project-community-orange.svg?colorA=3c3c3c&label=BuildTheEarth" alt="BuildTheEarth"></a>
    <a href="https://discord.com/invite/vgkspay"><img src="https://img.shields.io/discord/696795397376442440?label=discord" alt="discord"></a>
    <a href="COPYING.LESSER"><img src="https://img.shields.io/badge/license-LGPL--3.0-blue" alt="license"></a>
</p>

Client-only Fabric addon for [Distant Horizons](https://modrinth.com/mod/distanthorizons) that renders world stacks: several worlds stacked on top of each other show up as one continuous horizon. Made for the [Alps BTE](https://alps-bte.com) Build the Earth network, where the Alps are taller than Minecraft's build height and are split into vertically stacked worlds. Not an official Distant Horizons project.

![View from the Säntis summit (2,502 m) in the Terra-2 world, looking down on the Terra-1 world, rendered as one continuous landscape](docs/images/comparison-dh-addon.png)

> [!IMPORTANT]
> The addon needs the [Alps fork of the DHSupport server plugin](https://github.com/AlpsBTE/Alps-Distant-Horizons), which sends the stack information over its own channel. In singleplayer and on other servers DH works as usual, so the addon can stay installed everywhere.

## How it works

The server decides everything. The addon announces what this client can do, the plugin answers with the stacks it serves and the features it enables for each one, and the addon switches those on only while the player is in a layer of that stack.

| Feature | What it does |
|---|---|
| no-overwrite | The client keeps the server's combined stack LODs instead of replacing them with single-world ones built from loaded chunks |
| culling | DH's culling box spans the whole stack, so peaks from other layers don't vanish when only their top is in view, and keep their extra detail when you zoom in |
| near LODs | Lets the neighbouring layer's LODs render close to the camera, through DH's overdraw prevention (API override, never written to the player's config) |
| stack window | Lines every layer's LODs up in one shared Y window, so the layer below is visible from the layer above |
| extended height | The window holds 8191 blocks instead of 4095, so summits above 4095 blocks over the window base are not cut off. The server turns it on per stack (`addon.extended_height`) |

Each feature is only offered to the server if its DH hook passed the startup check. A DH update that breaks a hook switches off that one feature instead of crashing the game.

Extended height gives LOD heights a 13th bit, stored in otherwise unused bits of DH's data point ([protocol section 8](docs/addon-channel-protocol.md#8-data-point-layout-with-extended_height)). Everything below 4096 blocks keeps exactly DH's layout, so existing local LODs stay valid. To use DH's own layout instead, start the game with `-Dalpsdhaddon.extendedHeight=false`; extended-height stacks then show per-world LODs.

The addon keeps the stack information next to DH's local LODs, so they are also drawn at the right height when DH loads them without the server. The file is written the first time you enter the stack.

## Requirements

| | Version |
|---|---|
| Minecraft | 26.3 |
| Fabric Loader | 0.19.5 or newer |
| Fabric API | `fabric-command-api-v2` and `fabric-networking-api-v1` (both included in DH's jar) |
| Distant Horizons | 3.5.0 (works back to 3.4.0) |
| Java | 25 |
| Server | [Alps-Distant-Horizons](https://github.com/AlpsBTE/Alps-Distant-Horizons) 0.15.0-alps.5 or newer (DHSupport with the `dhsupport:addon` channel; older versions do not speak DH 3.4.0's protocol 17) |

## Installation

Put the addon's jar into your `mods` folder next to Distant Horizons, then join a server that runs the plugin. `/dhaddon` shows whether the server supports the addon.

## Commands

| Command | |
|---|---|
| `/dhaddon` | Status: server connection, current stack layer, features, hook check. Hover for details, click the buttons |
| `/dhaddon stacks` | Every stack the server announced, with its layers |
| `/dhaddon debug` | Hook results, offered features, hook counters, last culling pass, overdraw values |
| `/dhaddon reconnect` | Sends the handshake again |
| `/dhaddon rebuild` | Rebuilds DH's buffers from local data (no re-download) |

## Building

```
./gradlew build       # jar in build/libs/, runs the unit tests
./gradlew test        # codec against the protocol example bytes, session, culling box, near LODs, feature check,
					  # data point layouts against DH's own, audit of the DH jar for code that packs data points itself, mixin targets
./gradlew runClient   # dev client with DH 3.5.0, game dir in run/
```

Gradle picks a Java 25 toolchain by itself (`gradle/gradle-daemon-jvm.properties`), even if `JAVA_HOME` points to an older JDK.

### Layout

```
src/main/java/com/alpsbte/dhaddon/
  AlpsDhAddon.java   entrypoint: self-check, DH events, culling override, commands
  session/           addon channel (Hello out, Welcome and StackInfo in) and the stack session
  feature/           near LODs, stack culling, hook counters
  command/           /dhaddon and its chat formatting
  net/               wire format: protocol constants, messages, codec, Fabric payload
  compat/            mixin config plugin, startup check of the feature hooks, feature bits
  mixin/             no-overwrite, window base, zoom range, terrain wait and data point layout (extended height) mixins
```

### Protocol

The addon and the server plugin share no code. Both follow [`docs/addon-channel-protocol.md`](docs/addon-channel-protocol.md), which defines the channel's messages, encoding, features and versioning.

## Issues

Report bugs on the [issue tracker](https://github.com/AlpsBTE/Alps-DH-Addon/issues). Include the output of `/dhaddon debug`.

## License

[GNU LGPL v3.0](COPYING.LESSER) (it builds on the [GNU GPL v3.0](COPYING)), the same license as Distant Horizons. The icon is original artwork for this addon; it does not use the Distant Horizons logos.
