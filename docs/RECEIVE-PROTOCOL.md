# Receive protocol (Thor app, API 1)

For ThorBro on the PC (ThorBro issue #75). The Thor app runs this server only after the user presses **Start receiving** in the ThorBro tab, and stops it on **Stop** or when the app closes. Implementation: `receive/ReceiveServer.kt` (tested in `ReceiveServerTest`).

## Discovery

- **mDNS / DNS-SD:** service type `_thorbro._tcp`, instance name `ThorBro-<device model>`, the port in the SRV record, TXT `api=1`.
- **Fallback:** the Thor shows `address:port` in the ThorBro tab; the PC may let the user type it.
- The port is different on every start, and so is the code.

## Pairing and security

- The Thor shows a **6 digit code**. Every request except `GET /ping` must send it in the header `X-ThorBro-Code: 123456`.
- After **5 wrong codes** the server answers `429` to everything except `/ping` until it is restarted on the Thor (a new code).
- Only clients on the local network are served (private IPv4, IPv6 unique local, link-local, loopback); others get `403`.
- Plain HTTP, no TLS. The code travels in clear text on the LAN, so this is for a trusted home network.

## Endpoints

All answers are JSON with `Content-Type: application/json`. Errors look like `{"error":"message"}`.

### `GET /ping` (no code)

`200 {"app":"ThorBro","api":1,"version":"0.2.0"}`. Use it to check that the thing found is a ThorBro Thor.

### `GET /info`

`200 {"api":1,"freeBytes":123456789}`: free space in the destination folder. A wrong code gives `401`.

### `PUT /upload?name=<file name>[&dir=<folder>]`

Body: the raw file bytes. Required headers: `Content-Length` (no chunked encoding; `411` otherwise) and `X-ThorBro-Code`.

- `name`: URL-encoded file name, no folders (anything before the last `/` or `\` is dropped). `400` when empty or invalid.
- `dir` (optional): URL-encoded folder below the destination, e.g. `switch/update`. Created when missing. `..` is refused with `400`.
- The destination is the Thor's **Download** folder.
- A file is **never overwritten**: a taken name becomes `name (2).ext`. The answer says which name was used.
- The file is written as `<name>.thorbro-part` and renamed when complete, so an interrupted upload leaves no half file under the real name.

Answers: `201 {"saved":"name (2).ext","bytes":12345}`, `401` wrong/missing code, `429` locked, `400`, `411`, `507` not enough space, `500`.

## Example

```
curl -X PUT -H "X-ThorBro-Code: 123456" --data-binary @game.nsp \
  "http://192.168.1.20:41234/upload?name=game.nsp&dir=switch"
```

## Not in API 1

Resume of an interrupted upload, listing the Thor's folders, choosing the destination from the PC, TLS.
