# Build Mob History on GitHub

1. Create a **public or private** GitHub repository named `MobHistory`.
2. Extract this ZIP on your computer.
3. Upload **all files and folders inside** the extracted `MobHistory-GitHub` folder to the repository's `main` branch. Make sure `.github/workflows/build.yml` is included. (On GitHub's upload page, hidden folders may not show in a file picker; use GitHub Desktop or `git` if needed.)
4. Open the repository's **Actions** tab and select **Build Mob History**.
5. When the run finishes successfully, open the run and download the `MobHistory-JAR` artifact.
6. Extract the downloaded artifact ZIP and put the `.jar` inside your Minecraft `mods` folder. You also need Fabric Loader and Fabric API for Minecraft 1.21.11.

The build workflow compiles the source; this source ZIP itself is not a mod JAR. A successful green Actions run is required before installing it.

The mod only compares mobs currently loaded by your client between scans. It cannot prove that a player visited an area.
