# Building the APK from your phone (no PC needed)

I cannot generate the APK myself — this environment has a JRE only (no
Android SDK, no Gradle, no javac/kotlinc, and no network access), so there
is no way to actually compile the app here. That's not something I can work
around from inside this sandbox. The steps below are the minimum needed to
get a real, cloud-built APK using only your phone's browser. The workflow
file that does the actual building (`.github/workflows/build-apk.yml`) is
already included in this ZIP — you don't need to write or edit any YAML.

## Steps

1. **Create a free GitHub account** at github.com, if you don't have one
   (Sign up → email → done, all in the mobile browser).

2. **Create a new repository.** Tap the "+" in the top right → "New
   repository". Name it `SmartEditApp`. Leave it Public or Private, either
   works. Do **not** initialize with a README.

3. **Upload the project.** On the new (empty) repo's page, tap
   "uploading an existing file". Upload these from your phone's file
   manager — either:
   - the whole extracted `SmartEditApp` folder if your browser lets you
     pick a folder, **or**
   - just the single `SmartEditApp.zip` file (simplest — one file, no
     folder-structure headaches). The workflow already knows how to unzip
     it automatically if it finds it at the repo root.

   Commit directly to the `main` branch.

4. **That's it.** Uploading to `main` automatically triggers the build
   (the workflow file is already in the ZIP at
   `.github/workflows/build-apk.yml`). Go to the **Actions** tab of your
   repo, open the running "Build SmartEdit APK" job, and watch it work
   through: unzip → install Android SDK → run the 11 `SmartSyncEngine`
   unit tests → build the debug APK.

5. **Download the APK.** When the job finishes (green check, a few
   minutes), scroll to the bottom of that run's page to "Artifacts" and
   tap **SmartEditApp-debug-apk** to download a zip containing
   `app-debug.apk`. Unzip it on your phone and tap the `.apk` to install
   (you'll need to allow "install unknown apps" for your browser/files app
   the first time — Android will prompt you for this automatically).

## If the build fails

Open the failed step in the Actions log — it'll show the real compiler/
Gradle error. Paste that error back to me and I'll fix the actual line of
code or config causing it. I reviewed every file by hand and fixed three
real, high-confidence bugs I could find this way (see STATUS.md), but I
have never been able to run a real compiler against this code, so there
could still be something a live build turns up that a careful read can't.

## Alternative: GitHub Codespaces (if you want a real terminal instead)

If you'd rather have a full Linux environment in your browser (useful if
you want to keep editing code, not just build once), open your repo →
green "Code" button → "Codespaces" tab → "Create codespace on main". That
gives you a VS Code-in-browser with a real terminal and network access,
where `unzip SmartEditApp.zip && cd SmartEditApp && gradle wrapper && ./gradlew assembleDebug`
works directly. This is more powerful but requires typing a few commands;
the Actions workflow above needs none.
