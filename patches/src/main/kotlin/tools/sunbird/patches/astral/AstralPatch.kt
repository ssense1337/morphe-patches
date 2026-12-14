package tools.sunbird.patches.astral

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.listApkEntries
import app.morphe.patcher.patch.packageMetadata
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.stringOption
import java.util.function.Supplier
import org.w3c.dom.Element
import tools.sunbird.patches.Constants
import tools.sunbird.patches.INJECTED
import tools.sunbird.patches.launcherPatch

private const val LOADER_RESOURCE = "/astral/loader.dex"
private const val LIBRARY_ENTRY = "lib/arm64-v8a/libastral.so"
private const val HOST_ENTRY = "lib/arm64-v8a/libapp.so"
internal const val ASTRAL_FACTORY = "app.astral.android.Loader"

private val astralPreflight = patch {
    execute {
        val input = packageMetadata
        if (input.packageName != ORIGINAL_PACKAGE || input.versionCode.toIntOrNull() != Constants.ASTRAL_VERSION_CODE) {
            throw PatchException("Astral requires stock Discord ${Constants.ASTRAL_VERSION} (${Constants.ASTRAL_VERSION_CODE}).")
        }
        if (HOST_ENTRY !in listApkEntries("lib/")) {
            throw PatchException("Astral requires the arm64-v8a split. Supply the full Discord APKM.")
        }
        if (resourceFile("lib/arm64-v8a/$INJECTED", copy = false).exists()) {
            throw PatchException("Select either Astral or Sunbird, not both.")
        }
        verifyLoaderDexMatches(bundledResource(LOADER_RESOURCE), originalSignatureHex(), originalComponentFactory())
    }
}

@Suppress("unused")
val astralPatch = patch(
    name = "Astral",
    description = "Installs Astral on Discord 359.11 Alpha (arm64) and opens Phoenix's access gate. Select this instead of Sunbird.",
    default = false,
) {
    compatibleWith(Constants.COMPATIBILITY_DISCORD_ASTRAL)
    dependsOn(astralPreflight, launcherPatch, okHttpShapeFix)

    val packageName = stringOption(
        key = "packageName",
        title = "Package name",
        description = "Keep com.discord or use com.discord.astral to install alongside Discord.",
        default = ORIGINAL_PACKAGE,
    )

    extendWithAll {
        listOf(Supplier {
            val target = astralPackageName(packageName.value)
            val dex = bundledResource(LOADER_RESOURCE)
            val loader = if (target == ORIGINAL_PACKAGE) dex else retargetLoaderDex(dex, target)
            loader.inputStream()
        })
    }

    execute {
        val target = astralPackageName(packageName.value)
        document("AndroidManifest.xml").use { manifest ->
            val root = manifest.documentElement
            val application = root.getElementsByTagName("application").item(0) as Element
            application.setAttribute("android:appComponentFactory", ASTRAL_FACTORY)
            // Morphe may compress the loader; Android needs an extracted library to load it.
            application.setAttribute("android:extractNativeLibs", "true")
            if (target != ORIGINAL_PACKAGE) renameAstralManifest(root, application, target)
        }

        copyBundledResource("/astral/$LIBRARY_ENTRY", LIBRARY_ENTRY)
        for (relative in ASTRAL_RESOURCES) {
            copyBundledResource("/astral/assets/astral/$relative", "assets/astral/$relative")
        }
        openAccessGate()
    }
}

// A resource class loader cannot enumerate entries consistently across the JVM and Android.
private val ASTRAL_RESOURCES = listOf(
    "assets/background.svg",
    "assets/code.svg",
    "assets/logo-simple.svg",
    "assets/logo.svg",
    "assets/people.svg",
    "assets/plug.svg",
    "catalog/addons.zdict",
    "catalog/index.toml",
    "catalog/index.toml.sig",
    "catalog/themes/astral.toml",
    "catalog/themes/ember.toml",
    "catalog/themes/mana.toml",
    "catalog/themes/soft.toml",
    "changelog.md",
    "palettes/discord-raw.toml",
    "palettes/discord-semantic.toml",
    "palettes/phoenix-tokens.toml",
)

private fun openBundledResource(name: String) =
    object {}.javaClass.getResourceAsStream(name)
        ?: throw PatchException("Missing Astral resource $name in the patch bundle.")

private fun bundledResource(name: String) = openBundledResource(name).use { it.readBytes() }

private fun copyBundledResource(name: String, destination: String) {
    openBundledResource(name).use { input ->
        resourceFile(destination, copy = false).outputStream().use { input.copyTo(it) }
    }
}
