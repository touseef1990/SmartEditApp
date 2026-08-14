# Smart Edit — Android App, Stage 5 Status

## Environment reality check (read this first)
This pass's sandbox has: a JRE only (no `javac`, no `kotlinc`), no Gradle,
no Android SDK, and no network access. That means **no code in this
project — this pass or any prior one — has ever actually been compiled by
an assistant.** Everything below is a careful, line-by-line manual review,
not a build log. Given that constraint, this pass focused on the highest-
leverage thing possible: hunting for build-breaking configuration bugs
that a careful read *can* catch even without a compiler, and setting up a
real, working cloud build path (`.github/workflows/build-apk.yml`) so the
project can be compiled and turned into a real APK using only a phone
browser. See `BUILD_ON_PHONE.md` for the exact steps.

## What changed this pass (Stage 5) — three real, high-confidence Gradle/dependency bugs fixed
All three of these would have failed the build (or failed to resolve a
theme/symbol) the first time anyone actually ran Gradle against this
project. None were cosmetic.

1. **`org.jetbrains.kotlin.plugin.compose` doesn't exist for Kotlin 1.9.24.**
   Root `build.gradle.kts` declared this plugin at version `1.9.24`, but
   that plugin was only introduced starting with **Kotlin 2.0.0** — it has
   no `1.9.x` releases. This alone would abort the Gradle sync immediately
   with a "plugin not found" error, before a single line of app code was
   even touched. Fixed by removing the plugin (both from the root
   `apply false` declaration and from `app/build.gradle.kts`'s plugin
   block) and wiring the Compose Compiler the way Kotlin 1.9.24 actually
   supports: `composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }`
   inside the `android {}` block — `1.5.14` is the officially documented
   Compose Compiler version for Kotlin 1.9.24.

2. **Missing `com.google.android.material:material` dependency.**
   `themes.xml` sets `Theme.SmartEdit`'s parent to
   `Theme.Material3.DayNight.NoActionBar`. That style is defined by the
   classic View-based Material Components library
   (`com.google.android.material:material`), **not** by Compose Material3
   (`androidx.compose.material3:material3`) — these are two separate
   artifact families that are easy to conflate. The dependency was never
   declared, so the manifest's `android:theme` reference would fail to
   resolve at build time ("resource style/Theme.Material3.DayNight... not
   found"). Fixed by adding
   `implementation("com.google.android.material:material:1.12.0")`.

3. **Missing `androidx.lifecycle:lifecycle-runtime-compose` dependency.**
   `EditorScreen.kt` calls `viewModel.uiState.collectAsStateWithLifecycle()`.
   That extension function lives specifically in the
   `lifecycle-runtime-compose` artifact — neither `lifecycle-runtime-ktx`
   nor `lifecycle-viewmodel-compose` (the two lifecycle artifacts already
   present) provide it, so this would have been an unresolved-reference
   compile error. Fixed by adding
   `implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")`.

No application code (Kotlin logic, Compose UI, `SmartSyncEngine`, `Track`,
undo/redo, project persistence, export) was touched this pass — this was
purely a Gradle-configuration hardening pass, per your instruction not to
rewrite working code unnecessarily. Stage 4's fixes (real audio "move" via
`leadingGap`, the `VideoExporter` progress-polling threading fix) are
unchanged and still in place.

## New this pass: a real cloud build path
- **`.github/workflows/build-apk.yml`** — a GitHub Actions workflow that,
  on every push, installs JDK 17 + the Android SDK, runs the 11
  `SmartSyncEngineTest` cases, builds `app-debug.apk`, and uploads it as a
  downloadable build artifact. It auto-detects and unzips
  `SmartEditApp.zip` if that's what you uploaded (so you don't have to
  fight with uploading a nested folder structure from a phone) or works
  directly against committed source if you uploaded the raw files instead.
  Uses `gradle` directly (via `gradle/actions/setup-gradle`) rather than
  `./gradlew`, which sidesteps this repo's still-missing Gradle wrapper JAR
  entirely (that JAR is a compiled binary — genuinely impossible to
  hand-write without a JDK, which this sandbox doesn't have either).
- **`BUILD_ON_PHONE.md`** — the exact, minimal steps: create a GitHub repo,
  upload the zip, watch the Actions tab, download the APK. No local
  Android Studio, no terminal commands required for the default path.

## Known real gaps (carried over from Stage 4, still accurate)
- **`GainAudioProcessor` (export-time volume) is still unverified.** Custom
  `BaseAudioProcessor` subclasses are exactly the kind of code that's easy
  to get subtly wrong (buffer sizing, endianness) and only a real
  Transformer run confirms. First thing to stress-test once you have a
  build: export a clip with volume off 100% and listen for
  clipping/distortion/silence.
- **Audio volume doesn't preview live during playback** — only applied at
  export. Would need a custom `AudioProcessor` chain wired into the
  `ExoPlayer` instance itself, a distinct scoped task not attempted here.
- **Manual audio "move" can delay a clip and pull it back to flush (gap=0),
  but not move it earlier than where Manual Mode started** — no
  negative-gap/overlap concept, by design (matches the rest of the
  non-destructive editing model, which never allows overlapping segments).
- **No pinch-to-zoom, launcher icon is a simple placeholder shape** —
  cosmetic, non-blocking, left alone.
- **Waveforms aren't persisted** — re-derived from source on project load
  by design (correct, but means load time scales with clip length).

## Verification path
1. Follow `BUILD_ON_PHONE.md` to get a real Gradle build running on
   GitHub's servers.
2. Watch the Actions log for the `:core:test` step — confirms all 11
   `SmartSyncEngineTest` cases (7 original + 4 added in Stage 4 for the
   `leadingGap`/"move" feature) actually pass against a real JVM, which has
   never happened in any prior pass.
3. Watch the `:app:assembleDebug` step — this is the real, first-ever
   compile of every Kotlin file in `app/`. If anything beyond the three
   bugs above was missed by manual review, this is where it will surface,
   with an exact file/line in the log.
4. Download the APK artifact, install it, and go through Stage 4's
   device-verification checklist (import → trim/split/delete/reorder →
   Smart Sync toggle → manual audio move → save/load → export → listen for
   `GainAudioProcessor` artifacts).

## Next stage
My Voice AI is still intentionally not started. This pass didn't need to
touch it, and it shouldn't start until the above is confirmed on a real
build — which, for the first time, is now something that can actually
happen without owning a PC.
