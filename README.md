# Velocity

Native Kotlin and Jetpack Compose network diagnostics for Android 12+.

## Build

Use JDK 17, the Android SDK with platform 35 and build tools 34.0.0, and the checked-in Gradle wrapper.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The debug APK is in `app/build/outputs/apk/debug`. Android generates a local debug signing key. Never distribute the key. CI debug signatures can change between builds, so export history before uninstalling to change signatures. The repository contains no production signing material. Public-store distribution requires a separate stable signing process and device validation.

## Measurement protocol

Velocity uses the [documented Cloudflare speed test endpoints](https://github.com/cloudflare/speedtest#api-reference) with automatic anycast routing by default. This is an independent client with its own methodology. It does not use Cloudflare's scoring or reproduce the results of another app. Confirm provider terms and capacity before scaling distribution. Use an authorized dedicated origin for sustained deployments.

- One warm-up, then eight uncached HTTP probes. Idle latency is the median and jitter the mean absolute adjacent difference. Loaded probes run alongside each transfer. These are application-level response times. HTTP cannot directly report packet loss.
- Two or four concurrent HTTP/1.1 workers adapt payload size to observed completion times. Each phase stops scheduling requests after six seconds or the payload cap, allowing outstanding requests to finish. A call has a 12-second timeout. Caps are 6 or 96 decimal MB per direction plus protocol overhead.
- Sustained goodput uses transferred bytes divided by monotonic wall time, including request delays. Download samples count reads, uploads count acknowledged requests. Peak samples can be bursty. Short tests, proxy behavior, server capacity, CPU, radio transitions and buffering affect readings. A missing loaded sample stays unavailable. Activity thresholds are estimates, not certifications.
- Changing the active Android network aborts a run. Backgrounding cancels bulk tests. No continuous background service. History groups by visible name and transport, so redacted or identical names can combine connections. Signal and cellular details vary by device, permissions and active subscription.

## Optional origin

Run `node server/origin.mjs` with Node 22+ on a host you control. It binds to 127.0.0.1:8080. Use a trusted TLS reverse proxy on a dedicated hostname, allow only authorized clients, apply per-client rate and bandwidth limits, disable caching and compression, and allow 4 MB request bodies. Example Caddy configuration for an already access-controlled host:

```
speed.example.org {
    reverse_proxy 127.0.0.1:8080
}
```

Replace the hostname with your own DNS name and choose Settings → Test server → Custom in Velocity. The origin serves randomized payloads and discards uploads. It has no built-in user authentication. Do not expose an unrestricted bandwidth service.

## Release

Configure Pages to use GitHub Actions. Update versionCode and versionName together, then push a matching vX.Y.Z tag. The Android workflow tests, runs lint, verifies the debug APK, creates a release with SHA-256 and JSON metadata, and deploys the generated site. Set the Pages environment to permit version tags. To render locally, run `python3 site/build.py Velocity-debug.apk v1.0.0 jerryblum613-ops/velocity` from the root with the verified APK. Output is under build/site.

## Privacy

No login or analytics SDK. The selected server sees the client IP and traffic. DNS diagnostics resolve example.com. Local history can contain network names. Exports include those names, while shared PNG cards omit them. Clear history or disable saving in Settings. Optional phone and location permissions are requested only from Network. The widget caches the latest saved speeds locally.
