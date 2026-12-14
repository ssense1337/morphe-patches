package tools.sunbird.patches.astral

import app.morphe.patcher.patch.PatchException
import org.w3c.dom.Element

internal const val ORIGINAL_PACKAGE = "com.discord"

private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
private val PERMISSION_ELEMENTS = setOf("uses-permission", "permission", "uses-permission-sdk-23")
private val PERMISSION_ATTRIBUTES = listOf("android:permission", "android:readPermission", "android:writePermission")

internal fun astralPackageName(option: String?): String {
    val target = option?.trim().orEmpty().ifEmpty { ORIGINAL_PACKAGE }
    if (!target.matches(PACKAGE_NAME)) throw PatchException("Invalid Android package name: '$target'")
    return target
}

/** Rename package-owned identifiers, not implementation class names or external permissions. */
internal fun renameAstralManifest(root: Element, application: Element, target: String) {
    fun retarget(value: String): String = when {
        value == ORIGINAL_PACKAGE || value.startsWith("$ORIGINAL_PACKAGE.") ->
            target + value.removePrefix(ORIGINAL_PACKAGE)
        else -> value
    }

    fun retargetAttribute(element: Element, name: String) {
        if (element.hasAttribute(name)) element.setAttribute(name, retarget(element.getAttribute(name)))
    }

    val elements = root.getElementsByTagName("*")
    for (index in 0 until elements.length) {
        val element = elements.item(index) as Element
        if (element.tagName in PERMISSION_ELEMENTS) retargetAttribute(element, "android:name")
        for (attribute in PERMISSION_ATTRIBUTES) retargetAttribute(element, attribute)
        if (element.hasAttribute("android:authorities")) {
            val authorities = element.getAttribute("android:authorities").split(';').joinToString(";", transform = ::retarget)
            element.setAttribute("android:authorities", authorities)
        }
    }
    retargetAttribute(application, "android:taskAffinity")
    root.setAttribute("package", target)
}
