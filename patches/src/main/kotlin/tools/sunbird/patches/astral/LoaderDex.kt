package tools.sunbird.patches.astral

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.packageMetadata

/**
 * Verification for the vendored loader dex.
 *
 * The vendored `loader.dex` bakes in two per-build values: the host's original signing
 * certificate (hex, used to spoof `PackageInfo.signatures` so Discord's own signature check
 * passes) and the `appComponentFactory` it must delegate to. Both are length-bound inside the
 * dex string table, so they cannot be rewritten for a different value without a dex rebuild.
 * Instead the patch verifies the input APK matches what the vendored dex carries: the
 * certificate must be Discord's release certificate, and the factory the one of the pinned
 * Discord alpha. A different Discord build needs a loader.dex vendored from an astral build
 * that pins it.
 */

/** Discord's signing certificate fingerprint, from discordapp.com/.well-known/assetlinks.json. */
const val DISCORD_CERT_SHA256 =
    "3c39d23cf9367849a5c699395647fe0e5bfea5a1f1f40d8c717ddc70f8bfa113"

/** The appComponentFactory the vendored loader dex delegates to. */
const val VENDORED_FACTORY = "com.discord.phoenix_launch.FatClientComponentFactory"

/**
 * The leaf certificate of the highest signing scheme the patcher read, which is what Android
 * reports as the signer. Falls back to the first certificate when no chain is present.
 */
private fun endEntityCertificate(): java.security.cert.X509Certificate {
    val candidates = packageMetadata.signingCertificates.values.filter { it.isNotEmpty() }
        .ifEmpty { throw PatchException("The APK carries no signing certificate to spoof") }
    val certificates = candidates.maxBy { it.size }
    val issuers = certificates.map { it.issuerX500Principal }.toSet()
    return certificates.firstOrNull { cert -> cert.subjectX500Principal !in issuers }
        ?: certificates.first()
}

/** The hex-encoded DER of the APK's signing certificate, taken from the patcher's metadata. */
fun originalSignatureHex(): String {
    val certificate = endEntityCertificate()
    val digest = java.security.MessageDigest.getInstance("SHA-256").digest(certificate.encoded)

    val fingerprint = digest.joinToString("") { "%02x".format(it) }
    if (!fingerprint.equals(DISCORD_CERT_SHA256, ignoreCase = true)) {
        throw PatchException(
            "The APK is not signed by Discord's release key (SHA-256 $fingerprint). " +
                "Patch an unmodified Discord bundle so astral can spoof its original signature.",
        )
    }

    return certificate.encoded.joinToString("") { "%02x".format(it) }
}

/** The appComponentFactory of the APK being patched, read from the decoded manifest. */
fun originalComponentFactory(): String = try {
    app.morphe.patcher.patch.document("AndroidManifest.xml").use { document ->
        val application = document.getElementsByTagName("application").item(0)
        application.attributes.getNamedItem("android:appComponentFactory")?.nodeValue.orEmpty()
    }
} catch (error: PatchException) {
    throw error
} catch (error: Exception) {
    throw PatchException("Failed to read the appComponentFactory of the APK: $error")
}

/**
 * Checks the vendored loader dex already carries the signature hex and factory of the APK being
 * patched. Both are verified, never rewritten, because a different-length value would need a dex
 * rebuild the patch cannot do.
 */
fun verifyLoaderDexMatches(dex: ByteArray, signatureHex: String, factory: String) {
    if (!dex.containsAscii(signatureHex)) {
        throw PatchException(
            "The vendored loader dex does not carry the APK's signing certificate. Vendored " +
                "astral 0.14.0 targets Discord's release certificate; re-vendor loader.dex from " +
                "an astral build for this APK.",
        )
    }
    if (factory.isNotEmpty() && !dex.containsAscii(factory)) {
        throw PatchException(
            "The vendored loader dex delegates to $VENDORED_FACTORY but the APK declares " +
                "$factory. Vendored astral 0.14.0 targets the Discord alpha that uses it; " +
                "re-vendor loader.dex from an astral build for this APK.",
        )
    }
}

private fun ByteArray.containsAscii(text: String): Boolean {
    val pattern = text.toByteArray(Charsets.US_ASCII)
    if (pattern.isEmpty()) return true
    outer@ for (index in 0..size - pattern.size) {
        for (offset in pattern.indices) {
            if (this[index + offset] != pattern[offset]) continue@outer
        }
        return true
    }
    return false
}
