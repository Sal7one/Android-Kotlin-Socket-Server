# Sensor Socket protocol v1

Both programs use [the same Kotlin implementation](../protocol/src/main/kotlin/com/sal7one/protocol). Each TCP connection carries one TLS session. Integers and IEEE 754 single-precision floats use network byte order. No message contains an unbounded string or a peer-specified allocation size.

## Pairing

The desktop generates a new P-256 key pair, self-signed certificate and random credential at launch. Its display code encodes the first eight bytes of the SHA-256 digest of the DER-encoded SubjectPublicKeyInfo followed by four random bytes, shown as 24 hexadecimal characters. The first part is a **public** key identifier. Only the final four bytes are secret.

Android accepts TLS 1.2 or 1.3. It checks the leaf certificate's validity period and compares its public key identifier with the one entered by the user. The code obtained from the desktop is the trust anchor, independent of DNS and the system CA list. An invalid key ends the handshake before the phone sends the credential.

1. Over the authenticated TLS channel the phone writes four ASCII bytes `SSK1`, followed by the four raw secret bytes.
2. The server compares the secret and replies with one byte. `01` accepts, `02` rejects and `03` means another phone is already streaming. The latter two end the session.
3. Only after acceptance can the phone send sensor frames. Neither peer retries in plaintext.

This pairing method is intended for temporary use on a trusted LAN. It uses a truncated 64-bit key identifier and a 32-bit online credential. The receiver limits rejected attempts per IP and bounds concurrent peers. These limits do not prevent a distributed attack or denial of service. Anyone with the complete code can reconnect until the desktop process exits. Avoid exposing the listener to public networks.

## Streaming

| Header (hex) | Payload | Total bytes |
| --- | --- | ---: |
| `10` | No current reading | 1 |
| `11` | Light | 5 |
| `12` | X, Y, Z | 13 |
| `13` | Light, X, Y, Z | 17 |

Light is nonnegative lux. X, Y and Z are signed acceleration in m/s². All four values must be finite. Each frame replaces the previous snapshot, so missing fields clear old readings. An unknown header, a truncated frame or an invalid value ends that session. A valid frame gets one acknowledgement byte `06`.

The client waits for the acknowledgement before sending another snapshot and waits at least 50 ms between updates. New readings replace older unsent values. After roughly two seconds without a change it sends the current snapshot again as a heartbeat. Its TCP connect and read timeouts are five seconds.

The desktop admits up to four simultaneous connections, including the active stream. Each gets eight seconds for TLS and pairing, then ten seconds to finish each frame exchange. A watchdog checks deadlines every 250 ms. Five rejected attempts from one IP within 30 seconds block that address until the count falls below five. The server tracks up to 64 recently failing addresses. The Swing UI samples the latest state every 100 ms.
