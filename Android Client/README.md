# Android client

Open the **repository root** in Android Studio. Run the `app` module on Android 7.0 or later. The phone needs an accelerometer, a light sensor, or both. Only the internet permission is requested for streaming.

<p>
  <img src="../docs/android-dark.png" width="32%" alt="Dark mode with connection fields and live preview" />
  <img src="../docs/android.png" width="32%" alt="Connected in light mode" />
</p>

See [setup and pairing](../README.md#run-it-locally) and the [protocol](../docs/protocol.md).

- `data/SensorReadings.kt` registers listeners for a foreground collection.
- `data/SensorClient.kt` sends the latest snapshot over a persistent socket.
- `ui/AppViewModel.kt` owns the connection, validates user input and restores the last successful endpoint.
- `ui/MainActivity.kt` manages the activity lifecycle and responsive Compose screen.

Run `./gradlew :app:testDebugUnitTest :app:lintDebug` from the repository root. The Android JVM tests use the actual desktop server for the loopback test. Desktop dependencies are scoped to tests and stay out of the Android app.
