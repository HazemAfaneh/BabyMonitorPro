# BabyMonitor Pro protocol

Version **1** (`protocolVersion` in every handshake). LAN only — the broadcaster binds
`0.0.0.0` so other devices on the same WiFi can reach it, and nothing in the app ever
contacts a server outside that network.

- Transport: plain HTTP/1.1 and WebSocket on **port 47821** by default. Not 8080: that port is
  contested on a normal home network, and a camera that cannot bind offers no address at all.
- Discovery: mDNS service type `_babymonitorpro._tcp`.
- Pairing link: `bmpro://<host>:<port>`.

Everything below is served by the device running as **Camera**. Viewers are pure clients.

---

## Authentication

None. Every endpoint is open to any device on the local network, and traffic on the LAN is
unencrypted — v1 makes no claim beyond "it never leaves your network".

## Local network only

- **Camera.** Every request, WebSocket upgrades included, is checked against the address its
  socket really came from. Only `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`,
  `169.254.0.0/16` and loopback are served; anything else gets `403`. Forwarding headers are
  ignored.
- **Viewer.** Opens only those same addresses, `localhost`, and `.local` names, whether typed,
  scanned, opened from a link or remembered.
- **Limit.** A VPN or router that gives a remote device a private address, or rewrites its
  address to one, makes it look local. Only authentication would stop that.

---

## `GET /info`

Cheap identity probe. Used by the viewer before connecting and by anything that wants to
confirm a host is a BabyMonitor Pro camera.

```json
{
  "deviceName": "Nursery",
  "role": "camera",
  "protocolVersion": 1,
  "streaming": true,
  "videoWidth": 1280,
  "videoHeight": 720,
  "audioSampleRate": 16000,
  "batteryPercent": 82,
  "charging": true,
  "temperatureC": 31.5
}
```

Every field is always present, including ones sitting at their default — a viewer has no
other way to learn the geometry or the protocol version. Battery and temperature are `-1` where
the device cannot say.

---

## `GET /stream` — MJPEG video

```
Content-Type: multipart/x-mixed-replace; boundary=frame
```

Each frame:

```
--frame\r\n
Content-Type: image/jpeg\r\n
Content-Length: <n>\r\n
\r\n
<n bytes of JPEG>\r\n
```

- 12 fps at 720p by default, JPEG quality ~70. Both can be changed; see `SetCameraSettings`.
- `GET /stream?fps=<n>` asks the camera to send at most `n` frames a second to this viewer,
  for a connection that is paying for its data.
- `Content-Length` is authoritative. A decoder must not scan for the next boundary while
  bytes remain, because JPEG payloads can contain the boundary text.
- The connection stays open until the client drops it. Frames are dropped, never queued,
  for a slow viewer — the newest frame always wins.
- Native viewers decode frames and draw them with Compose. Web viewers hand the URL to an
  `<img>` element, which decodes `multipart/x-mixed-replace` natively.

> **UPGRADE PATH:** this is where WebRTC would replace MJPEG for lower latency and
> bandwidth. The seams are marked in `BroadcastServer` and `ViewerClient`.

---

## `WS /audio` — PCM audio

Binary WebSocket frames, each one chunk of raw PCM:

| Property | Value |
|---|---|
| Encoding | 16-bit signed, little-endian |
| Channels | 1 (mono) |
| Sample rate | 16 000 Hz |
| Chunk | ~100 ms = 1600 samples = 3200 bytes |

No container, no header, no timestamps: write the bytes to the platform's audio output as
they arrive. There is no jitter buffer by design — a monitor should be current, not smooth.

The socket carries audio from camera to viewer only. Two-way talk is an explicit v1
non-goal.

---

## `WS /control` — JSON messages

Text frames, one JSON object per frame, in both directions. Messages are a closed set
discriminated by a `type` field:

```json
{ "type": "MotionEvent", "atMillis": 1770000000000, "intensity": 0.42 }
```

Unknown fields are ignored and unknown `type` values are dropped, so a newer camera and an
older viewer keep working together.

### Viewer → camera

| Type | Fields | Meaning |
|---|---|---|
| `Hello` | `viewerName`, `protocolVersion` | Sent on connect. The camera replies with `Status`. |
| `SetSensitivity` | `motion` 0–100, `sound` 0–100 | Changes detection thresholds. The camera broadcasts a fresh `Status` to **all** viewers. |
| `SetCameraSettings` | `motionSensitivity`, `soundSensitivity`, `useFrontCamera`, `torchOn`, `deviceName`, `videoWidth`, `videoHeight`, `frameRate` | Every field optional; absent or null means "leave alone". A new size or rate reopens the camera, and every socket with it, so viewers reconnect. Values are not trusted: rates are clamped to 4–30, unsupported sizes ignored, names cut to 40 characters. |
| `Ping` | `nonce` | Latency probe. `nonce` is the sender's clock in millis. |

### Camera → viewer

| Type | Fields | Meaning |
|---|---|---|
| `Status` | `deviceName`, `protocolVersion`, `viewerCount`, `streaming`, `audioAvailable`, `motionSensitivity`, `soundSensitivity`, `uptimeMillis`, `batteryPercent`, `charging`, `temperatureC`, `usingFrontCamera`, `canSwitchCamera`, `torchOn`, `videoWidth`, `videoHeight`, `frameRate`, `soundLevel`, `motionLevel` | Sent on connect, on `Hello`, whenever a setting changes, and every 2 seconds. Unknown readings are `-1`. |
| `MotionEvent` | `atMillis`, `intensity` (0–1 changed-pixel ratio) | Motion crossed the threshold. |
| `SoundEvent` | `atMillis`, `level` (0–1 normalised RMS) | Sound crossed the threshold. |
| `Pong` | `nonce` | Echo of a `Ping`; the viewer derives round-trip latency from it. |

Both event types are debounced for 3 seconds on the camera, so a single burst of activity
produces one alert rather than a stream of them.

### Noticing a dead link

A device that loses power or WiFi never closes its sockets. The camera pings each WebSocket
every 10 seconds and drops a viewer that does not answer within 20. A viewer reconnects after
15 seconds of silence, and after about 30 seconds without a working picture *and* control
channel it raises its own "Lost the camera" alert — the one event the camera cannot send.

---

## Detection

Runs entirely on the camera; viewers only receive the events.

**Motion.** Each JPEG frame is decoded and downscaled to a 64×48 grayscale thumbnail. Pixels
whose brightness differs from the previous frame by more than 24 (of 255) count as changed.
Motion fires when the changed fraction crosses a sensitivity-derived threshold, linear from
`0.20` at sensitivity 0 down to `0.005` at sensitivity 100.

**Sound.** RMS of each PCM chunk, normalised against full scale. Fires above a threshold
falling geometrically from `0.25` at sensitivity 0 to `0.004` at sensitivity 100, because
loudness is heard in ratios.

Neither classifies anything: no cry detection, no ML. Motion reacts to a kicked-off blanket
as readily as to a baby sitting up, which is the correct bias for a monitor.

---

## Discovery

The camera advertises `_babymonitorpro._tcp` in the `local.` domain, with TXT records:

| Key | Value |
|---|---|
| `name` | Human-readable device name |
| `v` | Protocol version |

Implementations: `NsdManager` (Android), `NSNetService` (iOS), JmDNS (desktop). Browsers
have no mDNS API, so the web viewer always uses one of the two fallbacks below — as does
any device where discovery is blocked by network policy.

**Fallback 1 — manual entry.** `host` or `host:port`, local addresses only.

**Fallback 2 — pairing code.** The camera screen shows both its `host:port` in plain text
and a QR code encoding `bmpro://<host>:<port>`. Viewers with a camera scan it;
everyone else reads the address off the screen.
