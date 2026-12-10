# Addon channel protocol

Status: version 1. The addon and the [Alps fork of the DHSupport plugin](https://github.com/AlpsBTE/Alps-Distant-Horizons) both implement it, and both codecs are unit-tested against the examples in sections 4.4 and 4.5. The features `NO_OVERWRITE`, `CULLING`, `NEAR_LODS`, `STACK_WINDOW` and `EXTENDED_HEIGHT` (bit 4, section 8) are implemented on both sides.

This document is the only shared definition between the DHSupport plugin and the Alps DH Addon. Neither repository depends on the other's code. Both repositories follow this file. A change to the wire format changes this file first.

Plugin paths are relative to `src/main/java/no/jckf/dhsupport/`.

## 1. Scope

The channel tells the addon which worlds belong to a stack and which addon features it may use there. It tells the plugin which players have the addon and which features work on their client.

The channel does not carry LOD data. LODs, level init and requests still go over DH's own channel, `distant_horizons:msg`, unchanged. A player without the addon never sees this channel, and the plugin treats them like any other DH client.

## 2. Transport

| Property | Value |
|---|---|
| Channel | `dhsupport:addon`, a Minecraft custom payload (plugin message) in the play phase |
| Registration | Plugin: incoming and outgoing plugin channel on the Bukkit messenger. Addon: Fabric API networking, a client-to-server and a server-to-client payload type for the channel |
| Size | Client to server at most 32767 bytes, server to client at most 1 MiB (Minecraft's limits). The messages below stay far below both |
| Byte order | Big-endian, as Java's `DataOutput` and Netty's `ByteBuf` write it |

**Nothing is sent before `Hello`.** Paper silently drops plugin messages on channels the client has not registered, and the client registers this channel only when the addon is installed. So the server never starts the conversation: it only answers.

## 3. Encoding

Every message is one payload: a `u8` message type, followed by the message's fields in the order listed.

| Type | Meaning |
|---|---|
| `u8`, `u16`, `u32` | Unsigned integer of 1, 2 or 4 bytes. In Java, read into the next wider type or mask it |
| `i32` | Signed 32-bit integer, two's complement |
| `f32` | IEEE 754 single precision (`DataOutput.writeFloat`, `ByteBuf.writeFloat`) |
| `string` | `u16` length **in bytes**, then that many bytes of UTF-8. No terminator |
| `record` | `u16` length in bytes of the record's body, then the body. Used for list items, so that fields can be appended later (section 7) |
| `list<T>` | `u16` item count, then the items |

The plugin's `Encoder.writeShortString` writes the character count, not the byte count. That is the same for ASCII, and every string in this protocol is ASCII today, but both codecs of this channel write the byte count so the two never disagree.

## 4. Messages

| Type | Name | Direction | When |
|---|---|---|---|
| 0 | – | – | Reserved, never sent |
| 1 | `Hello` | client → server | Once the server has registered the channel (section 5.1) |
| 2 | `Welcome` | server → client | Answer to every `Hello` |
| 3 | `StackInfo` | server → client | After `Welcome`, and whenever its content changes for this player |

### 4.1 `Hello` (1)

| Field | Type | Content |
|---|---|---|
| `minProtocol` | `u16` | Oldest protocol version the addon speaks |
| `maxProtocol` | `u16` | Newest protocol version the addon speaks |
| `features` | `u32` | Features the addon can use on this client (section 6). Only bits whose hooks passed the self-check |
| `addonVersion` | `string` | The addon's mod version, at most 64 bytes. Shown in `/dhs`, not interpreted |
| `dhVersion` | `string` | The installed DH mod version, at most 64 bytes. Shown in `/dhs`; may later be used to pick per-DH-version behaviour |

### 4.2 `Welcome` (2)

| Field | Type | Content |
|---|---|---|
| `protocol` | `u16` | The version both sides use from now on: the highest one in both ranges. 0 when there is none |
| `features` | `u32` | Features this plugin build implements, for the addon's status display. What applies to a stack is in `StackInfo` |

With `protocol` 0 the addon stays inactive for the rest of the connection and the server sends nothing more. The server tells the player in chat which side is outdated, like it does for DH's protocol (`PluginMessageHandler.readPluginMessage`).

### 4.3 `StackInfo` (3)

A full snapshot of every stack that the addon may act on for this player. It replaces everything the previous `StackInfo` said. An empty list switches every addon feature off.

| Field | Type | Content |
|---|---|---|
| `stacks` | `list<record Stack>` | At most 64 |

`Stack`:

| Field | Type | Content |
|---|---|---|
| `name` | `string` | Stack name from `config.yml`, at most 64 bytes. Display only |
| `features` | `u32` | Features enabled for this stack and this player: the `Hello` bits, intersected with what the stack's config enables and what the plugin implements. The addon uses no other bit for this stack |
| `extentMinY` | `i32` | Lowest stack Y with terrain in any layer (inclusive): the lowest layer's `StackLayer.getStackMinY` |
| `extentMaxY` | `i32` | Highest stack Y with terrain in any layer (inclusive): the highest layer's `StackLayer.getStackMaxY` |
| `windowBase` | `i32` | Lowest stack Y of the window (`addon.window_base`). Only read with `STACK_WINDOW`; 0 otherwise |
| `nearLods` | `f32` | Overdraw prevention value for DH while the player is in this stack, 0.05 to 1.0 (`addon.near_lods`). Only read with `NEAR_LODS`; 0 otherwise |
| `layers` | `list<record Layer>` | At most 64, ordered from bottom to top |
| `windowHeight` | `u16` | Appended. Blocks the window covers from `windowBase`: 8191 with `EXTENDED_HEIGHT` (`addon.extended_height`), 4095 otherwise. A record without it means 4095 |

`Layer`:

| Field | Type | Content |
|---|---|---|
| `dimension` | `string` | The world's dimension key, at most 255 bytes, for example `minecraft:terra2`. The plugin sends the Bukkit world key (`World.getKey()`), which is what the client sees as its level's dimension and what `LevelInitMessage` carries as namespaced key |
| `levelKey` | `string` | The DH level key the server announces to **this player** for this world, at most 150 bytes. Without `STACK_WINDOW` it is the world's own key; with it, the stack key (section 5.3). Opaque to the addon: it only compares it |
| `offset` | `i32` | `StackLayer.getOffset`: stack Y = world Y + `offset` |

Server guarantees: a dimension appears in at most one layer of one stack, and every `levelKey` passes `LevelInitMessage.isValidLevelKey`.

### 4.4 Example

A stack `alps` with two layers, for a player whose addon offers `NO_OVERWRITE`, `CULLING` and `NEAR_LODS`, with `addon.near_lods` at 0.25 and no stack window. Byte strings are hex.

```
Hello      01  0001 0001  00000007  0005 302E312E30  0005 332E332E34
               min  max   features  "0.1.0"          "3.3.4"

Welcome    02  0001  00000007
               prot  features

StackInfo  03  0001                        1 stack
               005C                        record length 92
               0004 616C7073               "alps"
               00000007                    features
               FFFFFFC0  000017AF          extent -64 .. 6063
               00000000                    windowBase (unused)
               3E800000                    nearLods 0.25
               0002                        2 layers
               001E 0010 6D696E6563726166743A746572726131   0006 546572726131  00000000
                    "minecraft:terra1"                       "Terra1"         offset 0
               001E 0010 6D696E6563726166743A746572726132   0006 546572726132  00000FC0
                    "minecraft:terra2"                       "Terra2"         offset 4032
```

Both codecs have a unit test that decodes exactly these bytes. Since `windowHeight` was appended, the plugin writes `0FFF` after the layers, and the record length is 94 (`005E`).

### 4.5 Example with extended height

The same stack with `addon.window_base` -64 and `addon.extended_height` true, for a player whose addon offers bits 0 to 4. The stack has no near LODs, so `NEAR_LODS` is off.

```
Hello      01  0001 0001  0000001F  0005 302E312E30  0005 332E332E34

StackInfo  03  0001                        1 stack
               0084                        record length 132
               0004 616C7073               "alps"
               0000001B                    features NO_OVERWRITE, CULLING, STACK_WINDOW, EXTENDED_HEIGHT
               FFFFFFC0  000017AF          extent -64 .. 6063
               FFFFFFC0                    windowBase -64
               00000000                    nearLods (unused)
               0002                        2 layers
               0031 0010 6D696E6563726166743A746572726131   0019 6468732D737461636B3A616C70732D622D36342D6838313931  00000000
                    "minecraft:terra1"                       "dhs-stack:alps-b-64-h8191"                              offset 0
               0031 0010 6D696E6563726166743A746572726132   0019 6468732D737461636B3A616C70732D622D36342D6838313931  00000FC0
                    "minecraft:terra2"                       "dhs-stack:alps-b-64-h8191"                              offset 4032
               1FFF                        windowHeight 8191
```

Both codecs have a unit test that encodes and decodes exactly these bytes.

## 5. Behaviour

### 5.1 Session

1. **Join.** Paper announces its registered plugin channels to the client on join. The addon sends `Hello` as soon as the server has registered `dhsupport:addon`: on joining, if it is registered already, or when the registration arrives later. It sends it again whenever the server registers the channel again, for example after a server switch behind a proxy.
2. **Answer.** The server stores the player's addon state (`AddonState`), sends `Welcome`, then `StackInfo`. A new `Hello` replaces the state and gets the same answer.
3. **Updates.** The server sends a new `StackInfo` when its content changes for this player: config reload, a layer's world loading or unloading. A world change alone needs none, because the snapshot covers every stack.
4. **End.** Both sides drop the state on disconnect. The addon also drops it on every new play session, so a server without the plugin never inherits stack state from another one.

A player who never sends `Hello`, or gets `protocol` 0, is a plain DH client for the server.

### 5.2 Which level a layer applies to

The addon applies a `Layer` to a DH level only when both match:

- the level's dimension equals `dimension`, and
- the DH level's server level key (`IServerKeyedClientLevel.getServerLevelKey`) equals `levelKey`.

Otherwise nothing applies, even if the dimension matches. This is a safety rule: settings for the stack window can only act on a level whose local database holds stack data, never on one with single-world data.

The addon keeps the last `StackInfo` and applies it in DH's level load event, which fires before DH builds any buffers. A `StackInfo` that arrives while a level is loaded is applied to it at once. DH bakes the window base into each buffer when it builds it, so the addon clears DH's render cache if a buffer-shaping setting of a loaded level changed. With the key rule in 5.3 that only happens as a safeguard.

Conversions on the client, for a level in a layer with `offset`:

| Value | In the level's own Y |
|---|---|
| Window base (`getMinHeight` override) | `windowBase - offset`, so the layer's LODs line up with its vanilla chunks. Terra2 with base 0: -4032 |
| Culling extent | `extentMinY - offset` to `extentMaxY - offset` |

### 5.3 Level keys and ordering

With `STACK_WINDOW`, every layer of a stack gets the same level key, so the addon stores the stack once. The key also contains everything that shapes the client's buffers or the meaning of stored data: the window base, and the window height if it isn't 4095. A change to any of them gives a new key, so the client starts a new local database instead of mixing old and new data. The format is the plugin's choice: `<level_key_prefix>dhs-stack:<name>-b<windowBase>`, followed by `-h<windowHeight>` for extended height, where `<name>` is the stack name with every character except `a-zA-Z0-9_-` removed, for example `dhs-stack:alps-b0` or `dhs-stack:alps-b-64-h8191`. A stack whose key is invalid, or equal to a world's or another stack's key, gets no `STACK_WINDOW`; the plugin logs why. The server answers requests for a stack key only from the player it was announced to, for the layer their DH is in.

**Ordering.** When the level key the server announces for the player's current world changes, the server sends `StackInfo` first and the `LevelInitMessage` on DH's channel after it, from the same thread. Both channels share the player's connection, so the client receives them in that order. This covers a late `Hello`: DH asks for its level before `Hello` arrives and gets the world's own key. After `Hello` the server sends `StackInfo` with the stack key, then a new `LevelInitMessage`, and DH switches to the stack level. Until then the old level's key does not match, so 5.2 applies nothing to it.

### 5.4 Errors

- A message that cannot be decoded, or breaks a limit in section 4, is ignored and logged. Neither side disconnects the player over this channel.
- The server ignores messages of any type other than `Hello`. The client ignores types it does not know, so that new server messages need no new version.
- The server ignores a `Hello` with `minProtocol` above `maxProtocol`.

## 6. Features

Bits in `Hello.features`, `Welcome.features` and `Stack.features`. Unknown bits are sent as 0 and ignored when received.

| Bit | Mask | Name | Addon | Plugin |
|---|---|---|---|---|
| 0 | `0x01` | `NO_OVERWRITE` | `DhClientLevel.shouldProcessChunkUpdate` returns false | No stale marks, repairs or stale check for this player in this stack (`DhSupport.onSectionEnteredClientView`, `onSectionLeftClientView`, `repairClientLod`, `LodHandler.register`) |
| 1 | `0x02` | `CULLING` | Culling override with the stack extent, joined with DH's own box (main pass only, not the shader shadow pass) | Nothing beyond the extent in `Stack` |
| 2 | `0x04` | `NEAR_LODS` | Overdraw prevention set to `nearLods` through the DH API while in the stack, cleared on leaving. A value outside 0.05–1.0 is ignored | Enabled only in stacks with `addon.near_lods` set; sends its value in `nearLods` |
| 3 | `0x08` | `STACK_WINDOW` | `getMinHeight` (and later `getMaxHeight`) override with the window | Stack level key, stack LODs, pushes to every layer. Enabled only together with `NO_OVERWRITE`, so the client never stores LODs it built from one world's chunks in the stack's level |
| 4 | `0x10` | `EXTENDED_HEIGHT` | Data point layout of section 8, and a window of `windowHeight` blocks | Enabled only in stacks with `addon.extended_height` and only together with `STACK_WINDOW`. In such a stack a client without this bit gets no `STACK_WINDOW` either, since the stack's LODs use heights it can't read; it sees per-world LODs. Sends 8191 in `windowHeight` |
| 5–31 | | | Reserved | |

The addon offers a bit only if every hook the feature needs passed the self-check (`compat/SelfCheck`), so a DH update that breaks a mixin turns that one feature off on both sides. The plugin enables a bit for a stack only if the stack's config allows it: `addon.near_lods` for `NEAR_LODS`, `addon.enabled` for all.

`NO_OVERWRITE` covers sections the client receives after `StackInfo`. Sections it overwrote before, during a late `Hello`, already have stale marks; the plugin repairs those as usual.

## 7. Versioning

The current version is **1**.

- **No version change** for additions that old readers can skip: a new message type, a new feature bit, or a new field appended at the end of a message or a record. Readers ignore bytes after the last field they know: the rest of a message, or the rest of a record up to its length.
- **A new version** for anything else: a removed, reordered or retyped field, or changed meaning. The plugin then speaks the old and the new version side by side for at least one addon release, like it does for DH protocols 16 and 17.
- An appended field always has a default that means "as before" when it is missing.

## 8. Data point layout with `EXTENDED_HEIGHT`

DH (3.3.4 and 3.4.0) packs heights into 12 bits, so it can't hold more than 4095. With `EXTENDED_HEIGHT`, both sides use 13 bits, taking the extra bits from fields that have room to spare. Values below 4096 and IDs below 2^29 give exactly DH's bits, so per-world LODs and DH's own data stay valid both ways.

Full data point (`u64`, what DH stores and the plugin sends):

| Bits | DH | With `EXTENDED_HEIGHT` |
|---|---|---|
| 0–28 | ID bits 0–28 | ID (29 bits) |
| 29 | ID bit 29 | height bit 12 |
| 30 | ID bit 30 | bottom Y bit 12 |
| 31 | ID bit 31 | 0 |
| 32–43 | height | height bits 0–11 |
| 44–55 | bottom Y | bottom Y bits 0–11 |
| 56–59 | sky light | sky light |
| 60–63 | block light | block light |

Render data point (only in the client's memory, never sent):

| Bits | DH | With `EXTENDED_HEIGHT` |
|---|---|---|
| 0–3 | sky light | sky light |
| 4–7 | block light | block light |
| 8–19 | min Y | min Y bits 0–11 |
| 20–31 | max Y | max Y bits 0–11 |
| 32 | blue bit 0 | min Y bit 12 |
| 33–39 | blue bits 1–7 | blue bits 1–7 |
| 40–47 | green | green |
| 48 | red bit 0 | max Y bit 12 |
| 49–55 | red bits 1–7 | red bits 1–7 |
| 56–59 | alpha (4 bits) | alpha (4 bits) |
| 60–63 | Iris material | Iris material |

Red and blue are read with their lowest bit, as DH's own code does, so a colour can be off by 1/255; nobody can see that. Alpha keeps all of DH's 16 levels.

The plugin's `DataPointTest` and the addon's `ExtendedHeightTest` check the same bit patterns, for example ID 5, height 4106, bottom Y 4116: `5 | 1<<29 | 1<<30 | 10<<32 | 20<<44`.
