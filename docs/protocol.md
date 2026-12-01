# MC-serv protocol specification

## 1. Overview

MC-serv is a shared bank of BMP images, hosted on a TCP server and
accessed by several clients at the same time. The bank stores the
images as they were uploaded; clients ask the server for transformed
versions of them, computed on the fly (the same operations as PW1's
MC-cli). A client can:

- list the images currently available in the bank,
- upload an image to the bank,
- download an image from the bank,
- remove an image from the bank,
- get a mosaic ("pixel art") version of an image of the bank,
- get an image of the bank split into a grid of tiles.

Any client can upload, download or remove any image — the bank has no
notion of ownership or authentication, by design (see
[Design decisions](#5-design-decisions)).

## 2. Transport

- **TCP**, default port `7000` (overridable with `-p`/`--port` on both
  `server` and `client`). TCP rather than UDP because a BMP image is
  large binary data: a single lost or reordered byte corrupts it, and
  it does not fit in a UDP datagram (see
  [Design decisions](#5-design-decisions)).
- Commands are **UTF-8 text, one per line**, terminated by `\n` —
  same framing as the SMS protocol seen in class.
- **Binary payloads** (BMP images) cannot be framed the same way: a BMP
  file can contain any byte value, including `\n`, so it cannot be
  delimited by a line terminator. Instead, any command that carries a
  BMP payload includes the payload's exact size in bytes as the last
  argument on its command line; the receiver then reads exactly that
  many bytes immediately after the line, before parsing anything else.
- The client opens the connection and speaks first. There is no `JOIN`:
  the bank is not per-client, so no identification is needed.
- A client may send several commands on the same connection (REPL). It
  closes the connection when done; there is no explicit `QUIT` command
  (closing the socket is enough, same reasoning as SMS: a crashed
  client looks the same as one that quit cleanly).
- Unknown commands, or a command that cannot be parsed, get `ERROR 8`.

## 3. Messages

### Notes and Constraints
- **File size** Uploaded files are limited to 20 MB: a `<size>` larger
than 20 000 000 bytes is refused with `ERROR 5`.
- **Binary drain** Whenever UPLOAD raises an error (except 
for `ERROR 5`), the server must still read and ignore the <size> 
bytes before sending its ERROR response and waiting for the next 
command. Otherwise, the server will read the BMP binary payload as 
a text command and desynchronize everything. In the case of 
`ERROR 5`, the server closes the connection immediately after 
sending the error to avoid reading an arbitrarily large payload.
- **Naming convention** Because files that are uploaded can be 
downloaded locally, their names must exclude spaces, slashes, 
backslashes or dots. When using punctuation, hyphens and underscores 
are to be preferred. 
- **Grid** `MOSAIC` and `SPLIT` take a `<rows> <cols>` grid, in this 
order (same as MC-cli's `-r`/`-c`). The image is divided by integer 
division: every cell has the same size, the leftover pixels on the 
right/bottom edge are dropped. Each cell must be at least 1 pixel, i.e. 
`1 <= <rows> <= height` and `1 <= <cols> <= width`. The stored image is 
never modified.

### `LIST`

Request:
```
LIST\n
```

Response:
```
OK <count>\n
<name> <width>x<height>\n   (repeated count times)
```

No error case (an empty bank simply returns `OK 0\n`).

### `UPLOAD <name> <size>` + binary payload

Request:
```
UPLOAD <name> <size>\n
<size bytes of BMP data>
```

Response (success):
```
OK\n
```

Errors:
- `ERROR 1\n` — an image named `<name>` already exists in the bank.
- `ERROR 3\n` — the payload is not a valid BMP file (bad signature,
  compressed, unsupported bit depth, etc. — same checks as PW1's
  `BmpImage.readFrom`).
- `ERROR 5\n` — `<size>` exceeds 20 000 000 bytes (the server then
  closes the connection, see *Binary drain*).
- `ERROR 6\n` — forbidden name (contains a space, `/`, `\` or `.`).


### `DOWNLOAD <name>`

Request:
```
DOWNLOAD <name>\n
```

Response (success):
```
OK <size>\n
<size bytes of BMP data>
```

Errors:
- `ERROR 2\n` — no image named `<name>` in the bank.

### `REMOVE <name>`

Request:
```
REMOVE <name>\n
```

Response (success):
```
OK\n
```

Errors:
- `ERROR 2\n` — no image named `<name>` in the bank.

### `MOSAIC <name> <rows> <cols>`

Request:
```
MOSAIC <name> <rows> <cols>\n
```

The server takes the image `<name>` from the bank, divides it into a
`<rows>` × `<cols>` grid (see *Grid* above) and fills each cell with its
own average color (mean of the red, green and blue values of its
pixels, rounded) — the `mosaic` command of MC-cli. The result has the
size of the grid, i.e. the image minus the dropped pixels.

Response (success):
```
OK <size>\n
<size bytes of BMP data (the mosaic)>
```

Errors:
- `ERROR 2\n` — no image named `<name>` in the bank.
- `ERROR 7\n` — invalid grid (`<rows>` or `<cols>` <= 0, or larger than
  the image height / width).

### `SPLIT <name> <rows> <cols>`

Request:
```
SPLIT <name> <rows> <cols>\n
```

The server takes the image `<name>` from the bank and cuts it into
`<rows>` × `<cols>` tiles of the same size (see *Grid* above) — the
`split` command of MC-cli. It sends back every tile, row by row from
the top-left corner, each one preceded by its position and size:

Response (success):
```
OK <count>\n
<row> <col> <size>\n         (repeated count times,
<size bytes of BMP data>      count = rows × cols)
```

`<row>` and `<col>` start at 0. The client typically saves each tile as
`<row>_<col>_<name>.bmp`, like MC-cli.

Errors:
- `ERROR 2\n` — no image named `<name>` in the bank.
- `ERROR 7\n` — invalid grid (see `MOSAIC`), or more than 1024 tiles
  (`<rows>` × `<cols>` > 1024), to keep the response size reasonable.

### Error codes summary

| Code | Meaning | Raised by |
|---|---|---|
| `ERROR 1` | Name already taken | `UPLOAD` |
| `ERROR 2` | Image not found | `DOWNLOAD`, `REMOVE`, `MOSAIC`, `SPLIT` |
| `ERROR 3` | Invalid BMP payload | `UPLOAD` |
| `ERROR 4` | *No longer used* (code kept so the others don't change) | — |
| `ERROR 5` | File size limit | `UPLOAD` |
| `ERROR 6` | Unconventional name | `UPLOAD` |
| `ERROR 7` | Invalid grid | `MOSAIC`, `SPLIT` |
| `ERROR 8` | Unknown command | any |

### Unknown messages and messages sent at the wrong time

- **Unknown message**: a line whose command is unknown, or whose
  arguments are missing, extra or malformed (e.g. a non-integer size or
  grid), gets `ERROR 8`. The connection stays open and the server waits
  for the next command.
- **Message sent at the wrong time**: the protocol has no session state
  (no `JOIN`, no login, no multi-step exchange), so every command is
  valid at any moment of the connection. The only "wrong time" is the
  state of the shared bank: uploading a name that another client already
  took gets `ERROR 1`, and acting on an image that another client
  removed gets `ERROR 2`.
- **Server responses**: the client only reads after sending a command,
  so a server line that it does not expect (unknown `OK`/`ERROR` format,
  tile count or size out of range) is a protocol error: the client
  closes the connection.



## 4. Examples

### Success — two clients sharing the bank

```
Client A                         Server                         Client B
   |--- UPLOAD forest 352000 -------->|                               |
   |         <352000 bytes>           |                               |
   |<-------------- OK ---------------|                               |
   |                                  |<---------- LIST --------------|
   |                                  |--- OK 1\nforest 400x300 ----->|
   |                                  |<--- UPLOAD abstract 360000 ---|
   |                                  |          <360000 bytes>       |
   |                                  |-------------- OK ------------>|
   |                                  |<--- MOSAIC forest 15 20 ------|
   |                                  |--- OK 352000\n<...> --------->|
   |-------------- LIST ------------->|                               |
   |<-- OK 2\nforest ...\nabstract ...|                               |
```

Client A sees `abstract` in the bank right after client B uploaded it,
without reconnecting — proof that the bank is shared in real time.

### Success — splitting an image

```
Client                           Server
   |--- SPLIT forest 1 2 ------------>|
   |<-- OK 2 -------------------------|
   |<-- 0 0 176054\n<176054 bytes> ---|
   |<-- 0 1 176054\n<176054 bytes> ---|
```

### Error — duplicate name

```
Client A                         Server
   |--- UPLOAD forest 352000 -------->|
   |         <352000 bytes>           |
   |<-------------- OK ---------------|

Client B                         Server
   |--- UPLOAD forest 340000 -------->|
   |         <340000 bytes>           |
   |<------------ ERROR 1 ------------|
```

### Error — removing an image that doesn't exist

```
Client A                         Server
   |--- REMOVE unicorn --------------->|
   |<------------ ERROR 2 -------------|
```

## 5. Design decisions

- **TCP over UDP** BMP payloads are large binary data where the loss or 
reordering of a single byte corrupts the entire image, and far exceeds 
the size of a UDP datagram; TCP guarantees the reliability and order of 
the flow.
- **File size limit** The maximum size of 20MB is applied to any file 
that is uploaded to a server, so as to keep the memory usage to a 
minimum.
- **No authentication / ownership.** The grading rubric does not score
  security, and the course's own SMS model has no notion of permissions
  either (`JOIN` only picks a name, it doesn't protect anything). Adding
  client identity and per-image ownership would mean a login-like
  handshake, per-connection state, and more error cases to test, for no
  points gained — not worth it given the timeline. Any client can
  therefore `REMOVE` any image.
- **Length-prefixed binary framing**, rather than a text delimiter, so
  that BMP payloads (arbitrary bytes) can be transmitted safely over the
  same line-oriented connection used for commands.
- **The bank keeps the original images; transformations are computed on
  request.** `MOSAIC` and `SPLIT` work on an image already in the bank,
  so the client sends it once and can then ask for as many versions as
  it wants (different grids) without re-uploading it.
- **Reuses PW1's `BmpImage` and algorithms** (integer-division grid,
  rounded average color) rather than reimplementing them: `MOSAIC` and
  `SPLIT` give byte-for-byte the same result as MC-cli's `mosaic` and
  `split`.
