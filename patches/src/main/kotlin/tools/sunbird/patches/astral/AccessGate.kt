package tools.sunbird.patches.astral

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.resourceFile
import java.security.MessageDigest
import tools.sunbird.patches.Constants

/** The host library that carries Phoenix's access gate in the pinned arm64 build. */
private const val HOST_LIBRARY = "lib/arm64-v8a/libapp.so"

/** Stock SHA-256 of that library, so a different build fails instead of NOP-ing the wrong branch. */
private const val HOST_SHA256 = "ea8876b89f3a2de7ed8c0e845b58745579d01bbca57b7d7ca3993bc5a2791ea8"

/**
 * The `b.eq` that jumps past the grant in the pinned `libapp.so`. Accounts outside Discord's test
 * group take that branch and Phoenix reports No Access; NOP it so the grant path always runs.
 */
private const val GRANT_BRANCH_OFFSET = 0x2194f18

/** `b.eq 0x2194f40`, the stock instruction at [GRANT_BRANCH_OFFSET]. */
private val GRANT_BRANCH = byteArrayOf(0x40.toByte(), 0x01, 0x00, 0x54)

/** `nop`, what Astral's own sideload patcher writes over the branch. */
private val NOP = byteArrayOf(0x1f, 0x20, 0x03.toByte(), 0xd5.toByte())

/**
 * Opens Phoenix's access gate the way Astral's sideload build does. Astral's runtime cannot do it
 * here: `patch_plan` only returns evaluator sites, and this build gates through an inline branch.
 */
internal fun openAccessGate() {
    val library = resourceFile(HOST_LIBRARY)
    val bytes = library.readBytes()
    if (bytes.size < GRANT_BRANCH_OFFSET + NOP.size) {
        throw PatchException("Phoenix access gate is missing from $HOST_LIBRARY.")
    }

    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    if (digest != HOST_SHA256) {
        throw PatchException(
            "$HOST_LIBRARY is not the stock ${Constants.ASTRAL_VERSION} library, so its access gate cannot be opened safely.",
        )
    }

    val at = GRANT_BRANCH_OFFSET
    val current = bytes.copyOfRange(at, at + NOP.size)
    if (current.contentEquals(NOP)) return
    if (!current.contentEquals(GRANT_BRANCH)) {
        throw PatchException("Phoenix access gate branch changed at $HOST_LIBRARY:$at.")
    }

    NOP.copyInto(bytes, at)
    library.writeBytes(bytes)
}
