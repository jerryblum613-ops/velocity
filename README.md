# Velocity 5.0

[Score formula, activity rules and national reference sources](SCORING.md)

Native Kotlin and Jetpack Compose network diagnostics for Android 12+.

Velocity has four tests. **Speed** measures sustained transfer rates and responsiveness. **Gaming** samples idle timing 24 times and increases the probe frequency during transfers. **Stability** measures HTTP availability, median and 95th percentile response times across 60, 180 or 300 probes, with a separate DNS resolution check. **Wi-Fi** plots the signal Android reports and records user-positioned readings on a four-by-six grid. Unmeasured cells stay empty.

History saves Speed and Gaming runs. The Wi-Fi grid is temporary. With saving enabled, the most recent completed Stability probe list and a timestamped Wi-Fi reading for installed widgets stay on device until replaced or cleared. No indoor position is inferred. The grid is a schematic, not a geographically calibrated map.

[Download website](https://velocity-android-speed-test.extraordinarylotus3.chatgpt.site) · [Latest debug APK](https://github.com/jerryblum613-ops/velocity/releases/latest/download/Velocity-debug.apk) · [Release notes and checksums](https://github.com/jerryblum613-ops/velocity/releases) · [Build status](https://github.com/jerryblum613-ops/velocity/actions/workflows/android.yml)

## Visual review

[Browse the full-resolution Dark and Light gallery](https://velocity-android-speed-test.extraordinarylotus3.chatgpt.site/gallery.html). The speed dial uses a logarithmic scale, with the numeric rate displayed in the selected unit. The stability timeline shows one segment per HTTP probe. Missing samples leave gaps in the graph. History supports tapping or dragging on the chart, with accessibility progress actions for changing the selection.

GalleryTest renders 432 × 960 dp at 3× using Android 14 Robolectric. The JVM-only fixtures are labeled as sample data. The test suite also checks compact phones and a tablet. Run the full tests before rendering the download site. If captures have been cleared, add `--rerun-tasks` to regenerate them. The screenshot archive is attached to each tagged release. These renders cannot establish device frame rates or real-world network accuracy.

## Build

Use JDK 17, the Android SDK with platform 35 and build tools 34.0.0, and the checked-in Gradle wrapper.

```sh
./gradlew -PparallelInstall=true testDebugUnitTest lintDebug assembleDebug
```

The debug APK is in `app/build/outputs/apk/debug`. Android generates a local debug signing key. Never distribute the key. CI debug signatures can change between builds, so export history before uninstalling to change signatures. The repository contains no production signing material. Public-store distribution requires a separate stable signing process and device validation.

## Measurement protocol

Velocity uses the [documented Cloudflare speed test endpoints](https://github.com/cloudflare/speedtest#api-reference) with automatic anycast routing by default. This is an independent client with its own methodology. It does not use Cloudflare's scoring or reproduce the results of another app. Confirm provider terms and capacity before scaling distribution. Use an authorized dedicated origin for sustained deployments.

- One warm-up, then eight (Gaming: 24) uncached HTTP probes. Idle latency is the median and jitter the mean absolute adjacent difference. Loaded probes run alongside each transfer. These are application-level response times. HTTP cannot directly report packet loss.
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

Configure Pages to use GitHub Actions. Update versionCode and versionName together, then push a matching vX.Y.Z tag. The Android workflow tests, runs lint, verifies the debug APK, creates a release with SHA-256 and JSON metadata, and deploys the generated site. Set the Pages environment to permit version tags. To render locally, run `python3 site/build.py Velocity-debug.apk v5.0.0 jerryblum613-ops/velocity` from the root with the verified APK. Output is under build/site.

## Privacy

No login or analytics SDK. The selected server sees the client IP and traffic. DNS diagnostics resolve example.com. Local history can contain network names. Exports include those names, while shared PNG cards omit them. Clear history or disable saving in Settings. Optional phone and location permissions are requested only from Network. The widget caches the latest saved speeds locally.

## Website verification

Run `python3 site/verify.py build/site` after publication to compare the link in the generated HTML to the hosted release, or pass the HTTPS site root as the argument. The independent static website also checks GitHub’s latest release metadata when loaded, retaining the embedded download if the API is unavailable. The APK name and repository are validated before switching the link.

## Interaction review

On a disposable Android 14 emulator, run `./gradlew -PparallelInstall=true assembleDebug` and `python3 .github/device.py` with adb on PATH. This changes the emulator's connectivity, size and density. Recreate the emulator afterwards. The device workflow follows this path and uploads screenshots, a recording, launch timing, crash logs and frame statistics. The test contacts the configured measurement endpoint in low-data mode. Check the outcome screenshot for service availability. Timing on a virtualized debug build cannot predict flagship refresh rates.

For a manual pass, start Speed and immediately stop. Check that no record appears, then repeat while changing networks. Scrub a completed chart horizontally, pinch to zoom, reset the range, then scroll vertically from inside the graph. In History select two rows and open and dismiss a detail sheet. Check TalkBack progress actions. Toggle Reduce motion, switch themes and repeat with Android animator scale disabled. Deny optional permissions and confirm the rest of Network works. Validate physical haptics, Wi-Fi roaming and radio permissions on hardware.

Local insight comparisons use previous Speed results with the same visible network name, transport and server. A record requires three earlier results within seven days. The monthly baseline needs at least three earlier runs. Different access points can share a name. Estimates describe only the tested route.


## Interactive measurements and launcher widgets

Tap or drag across a trace to inspect a reading. In History, Show median restores the summary. Response history covers completed tests only. Stability marks HTTP delays of 150 ms and up with dots and missed replies with dashes. These are endpoint observations, not a packet loss estimate. The route diagram shows directional activity from Velocity transfers only, with no per-hop timing inference.

Add Speed, Quality, Downloads, Wi-Fi signal, Quick test or Reliability from the Android widget picker. Quick test opens Speed and waits for confirmation before consuming data. Speed and Downloads reflect saved runs, with up to 24 in the trend. Wi-Fi refreshes from foreground observations up to once per 30 seconds. Reliability reports the entire last completed session and shows its final 60 checks. Snapshots use local dates and times, require no background tests and are removed with Clear saved results.

### Installing beside an older debug build

Android requires the same signing certificate for in-place updates. The 4.0.0 and 4.1.0 release certificates differ. For a separate installation, build with `./gradlew -PparallelInstall=true assembleDebug`. This uses a separate package and sharing authority, keeps the original installation intact, and starts with its own empty history. The published APK check exercises the two installations on a disposable emulator.
