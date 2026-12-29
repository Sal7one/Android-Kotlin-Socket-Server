# Sensor Socket

See the light level and motion of an Android phone on your computer. The Compose app shows a local preview, then streams readings over one paired TLS connection to a Kotlin Swing dashboard. No cloud service or account is involved.

<p>
  <img src="docs/android.png" width="25%" alt="Android app streaming light and three accelerometer axes" />
  <img src="docs/desktop.png" width="70%" alt="Receiver displaying sample readings from a connected phone" />
</p>

**Upgrading an existing installation?** Update both programs together. This version replaces the original text protocol. It keeps the Android package name, saved address and port, and the default TCP port **35642**.

## Run it locally

Use JDK 17 and run the commands from the repository root. On Windows use `gradlew.bat` in place of `./gradlew`.

1. **Launch the desktop receiver** in a graphical session. The desktop-only build works without the Android SDK.

   ```sh
   ./gradlew -PdesktopOnly :server:run
   ```

2. **Install the Android app** on a phone running Android 7.0 or later. Open the repository root in Android Studio and run the `app` configuration. For a command-line build, install SDK platform 36 and Build Tools 35.0.0, set `ANDROID_HOME` or `sdk.dir` in the root `local.properties`, and run the following with your test device connected.

   ```sh
   ./gradlew :app:installDebug
   ```

3. **Pair on a trusted network.** Join the same Wi-Fi network. Enter the desktop IPv4 address, port and pairing code shown in the receiver. The six groups of four hexadecimal characters are case-insensitive. Spaces and hyphens are optional. On the standard Android Emulator, use **10.0.2.2** to reach the host.
4. Tap **Connect**. The desktop shows the connected phone and its latest readings. **Disconnect**, leaving the app or turning off the display stops the foreground stream. Rotation preserves the session. Reconnect explicitly when you return.

A phone with either sensor can stream. Ambient light is measured in lux. The three accelerometer axes are signed values in m/s², including gravity. A dash on the desktop means no value has arrived for that sensor. Zero is a valid reading.

## Privacy and network access

- Each desktop launch creates a new in-memory key and pairing code. Read the code directly from the desktop. Keep it private and restart the server to revoke it. **Copy code** puts the credential on the system clipboard.
- Android checks the server key against the code during TLS setup before sending a credential or any readings. There is no plaintext fallback. Android saves only the last successfully paired IPv4 address and port. Neither program records a sensor history.
- The listener binds all network interfaces. The address selector helps identify the right route to the phone. It does not restrict the listener. Limit inbound TCP 35642 to your trusted LAN and avoid forwarding the port to the internet.
- Only one phone can stream at a time. See the [protocol and limits](docs/protocol.md) for framing, pairing and timeouts.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Cannot reach the receiver | Verify the port, local firewall, Wi-Fi client isolation and VPN routing. Choose an address on the phone's network if the desktop has several. |
| Pairing failed | Re-enter the current code. Check both clocks. After five failed credential checks from one address, wait 30 seconds. |
| Receiver busy | Disconnect the previous phone. An abandoned connection expires after about ten seconds. |
| No sensors available | The app needs a light sensor or accelerometer. On an emulator, check the virtual sensor settings. |
| Port already in use | Close the other listener before opening another receiver. |

## Build and test

The Gradle wrapper selects JDK 17 for the build daemon. `app` is the [Android client](Android%20Client/), `server` is the [Swing receiver](Kotlin%20Server%20Socket/), and [protocol](protocol/) contains the wire format and TLS client shared by both.

```sh
# Protocol and desktop tests, including real TLS sockets on loopback
./gradlew -PdesktopOnly :protocol:test :server:test

# Android JVM tests, end-to-end streaming, lint, debug APK and UI test APK
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest

# Run Compose tests on a connected test phone or emulator
./gradlew :app:connectedDebugAndroidTest

# Desktop distribution with dependencies and launchers for Windows and Unix
./gradlew -PdesktopOnly :server:distZip
```

The debug APK is under `Android Client/app/build/outputs/apk/debug/`. Extract the desktop ZIP from `Kotlin Server Socket/build/distributions/` and launch `bin/sensor-socket` or `bin/sensor-socket.bat` with Java 17 installed.
