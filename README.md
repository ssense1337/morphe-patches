# Sunbird and Astral Patches

A [Morphe](https://github.com/MorpheApp) patch bundle for Discord. Morphe Manager applies the patch to your own Discord bundle and signs the resulting APK with your key.

## Install

1. Import the release `.mpp` in Morphe Manager as a patch source.
2. Supply the **full, unmodified Discord APKM** for your selected patch. A base APK alone is not enough. Keep the device's density and language splits; missing splits can leave icons blank.
3. **Select one loader:** Sunbird or Astral. Do not enable both.

**Astral is experimental:** Discord **359.11 Alpha (`359211`)**, **arm64-v8a** only. Its HTTP compatibility fix is automatic, and the patch opens Phoenix's access gate for accounts outside Discord's test group, as Astral's own sideload build does. To keep stock Discord installed alongside it, set Astral's **Package name** option to `com.discord.astral`. Leave it as `com.discord` to keep Discord's package ID. Android cannot update an installed app with an APK signed by a different key.

Sunbird retains its own compatibility targets in Morphe Manager. Astral's iOS and Xposed builds are not part of this bundle.

## Build

Requires JDK 21, Bash, `curl`, `unzip`, and `sha256sum`. The public Gradle build does not require a GitHub token.

```sh
base=https://assets.sunbird.tools/plugins
dir=patches/src/main/resources/loader
mkdir -p "$dir"
for abi in arm64 armv7; do
  curl -fsSL "$base/libphoenix-android-$abi.so" -o "$dir/libphoenix-$abi.so"
  curl -fsSL "$base/libshadowhook_nothing-$abi.so" -o "$dir/libshadowhook_nothing-$abi.so"
done
bash scripts/fetch-astral.sh
./gradlew :patches:buildAndroid :patches:generatePatchesList
```

CI fetches the same inputs. The Astral script verifies the pinned upstream archive before extracting assets. The bundle lands in `patches/build/libs/`. Publish the `.mpp`, not a patched Discord APK or a signing keystore.

## Upstream source and licenses

The patch code is [GPLv3](LICENSE). The bundle includes components from [Astral 0.15.1](https://github.com/astral-app/astral/releases/tag/v0.15.1), licensed under AGPLv3. Its [corresponding upstream source](https://github.com/astral-app/astral/archive/8eecb8c8651822c753b7ecbf24dd037c88cae052.tar.gz), license, and release reference are also identified in `astral/SOURCE.txt` and `astral/LICENSE` inside the bundle.

## Releases

A `fix:` or `feat:` commit can cut a prerelease on `dev`. Merging `dev` into `main` cuts a stable bundle release; Astral's target remains marked experimental.
