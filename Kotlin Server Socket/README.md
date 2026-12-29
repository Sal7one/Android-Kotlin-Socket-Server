# Desktop receiver

Run `./gradlew -PdesktopOnly :server:run` from the **repository root** with JDK 17 in a graphical session. Use the address and pairing code displayed in the window to connect the [Android client](../Android%20Client/).

The receiver supports one active phone. `ServerIdentity` creates a temporary certificate and code. `SocketServerRepository` bounds handshake work and frame deadlines. `Main` hands the latest snapshot to Swing at most ten times per second, keeping network I/O off the UI thread.

Run `./gradlew -PdesktopOnly :server:test :server:distZip` to run the tests and create a ZIP with both launch scripts and all dependencies. The standalone server JAR needs its companion libraries.

See [setup and troubleshooting](../README.md) and the [wire protocol](../docs/protocol.md).
