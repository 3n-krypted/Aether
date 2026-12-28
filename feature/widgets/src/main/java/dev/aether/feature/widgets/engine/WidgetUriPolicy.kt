package dev.aether.feature.widgets.engine

import java.util.Locale

sealed interface UriValidationResult {
    val isAllowed: Boolean

    data class Valid(
        val normalizedUri: String,
        val warning: String? = null
    ) : UriValidationResult {
        override val isAllowed: Boolean = true
    }

    data class Blocked(
        val scheme: String,
        val message: String
    ) : UriValidationResult {
        override val isAllowed: Boolean = false
    }

    data class Invalid(
        val message: String
    ) : UriValidationResult {
        override val isAllowed: Boolean = false
    }
}

/**
 * Shared URI validation and scheme allow/block policy used by both
 * runtime launching ([WidgetUriLauncher]) and Studio inline validation.
 *
 * Security policy:
 * - Allowed: `aether://`, `http://`, `https://`, `mailto:`, `tel:`, `sms:`, `smsto:`, `geo:`,
 *   and valid RFC-3986 third-party app custom schemes (launched with `CATEGORY_BROWSABLE`).
 * - Blocked: `file`, `content`, `javascript`, `data`, `intent`, `blob`, `about`, `vbscript`.
 */
object WidgetUriPolicy {

    val BLOCKED_SCHEMES: Set<String> = setOf(
        "file",
        "content",
        "javascript",
        "data",
        "intent",
        "blob",
        "about",
        "vbscript"
    )

    private val SCHEME_RE = Regex("^[a-z][a-z0-9+.-]*$")
    private val BARE_DOMAIN_RE = Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+([/?#].*)?$")

    fun validate(rawUri: String, allowBlank: Boolean = false): UriValidationResult {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) {
            return if (allowBlank) {
                UriValidationResult.Valid(normalizedUri = "")
            } else {
                UriValidationResult.Invalid("Enter a URI or pick a shortcut")
            }
        }
        if (trimmed.any { it.code < 0x20 || it.code == 0x7F }) {
            return UriValidationResult.Invalid("URI contains invalid control characters")
        }

        val colonIdx = trimmed.indexOf(':')
        if (colonIdx <= 0) {
            return if (BARE_DOMAIN_RE.matches(trimmed)) {
                UriValidationResult.Invalid("Missing scheme — did you mean https://$trimmed?")
            } else {
                UriValidationResult.Invalid("Missing URI scheme (e.g. https:// or fb://)")
            }
        }

        val scheme = trimmed.substring(0, colonIdx).lowercase(Locale.US)
        if (!SCHEME_RE.matches(scheme)) {
            return UriValidationResult.Invalid("Invalid URI scheme '$scheme'")
        }
        if (scheme in BLOCKED_SCHEMES) {
            return UriValidationResult.Blocked(
                scheme = scheme,
                message = "'$scheme:' links are blocked for security"
            )
        }

        val afterColon = trimmed.substring(colonIdx + 1)
        if (afterColon.isBlank()) {
            return UriValidationResult.Invalid("Incomplete '$scheme:' link")
        }

        return when (scheme) {
            "aether" -> validateAetherUri(trimmed)
            "http", "https" -> validateWebUri(scheme, trimmed, afterColon)
            "mailto", "tel", "sms", "smsto", "geo" -> {
                val cleanBody = afterColon.trim()
                if (cleanBody.isEmpty()) {
                    UriValidationResult.Invalid("Enter a destination after '$scheme:'")
                } else {
                    UriValidationResult.Valid(trimmed)
                }
            }
            else -> validateCustomAppUri(scheme, trimmed, afterColon)
        }
    }

    fun isAllowedForLaunch(rawUri: String): Boolean = validate(rawUri, allowBlank = false).isAllowed

    fun validatePair(
        primaryUri: String,
        fallbackUri: String?
    ): Pair<UriValidationResult, UriValidationResult> {
        val primary = validate(primaryUri, allowBlank = false)
        val fallback = validate(fallbackUri.orEmpty(), allowBlank = true)
        return primary to fallback
    }

    private fun validateAetherUri(trimmed: String): UriValidationResult {
        val parsed = AetherUriCatalog.parseAetherRoute(trimmed)
            ?: return UriValidationResult.Invalid("Enter an aether:// shortcut host (e.g. aether://clock)")
        val known = AetherUriCatalog.findShortcut(trimmed)
        return if (known != null) {
            UriValidationResult.Valid(normalizedUri = trimmed)
        } else {
            UriValidationResult.Valid(
                normalizedUri = trimmed,
                warning = "Unknown aether://${parsed.routeKey} shortcut — falls back to Aether or Fallback URI"
            )
        }
    }

    private fun validateWebUri(
        scheme: String,
        trimmed: String,
        afterColon: String
    ): UriValidationResult {
        if (!afterColon.startsWith("//")) {
            return UriValidationResult.Invalid("Use $scheme:// followed by a domain")
        }
        val rest = afterColon.substring(2)
        val authority = rest
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .trim()
        if (authority.isEmpty() || authority.any { it.isWhitespace() }) {
            return UriValidationResult.Invalid("Enter a valid $scheme:// domain")
        }
        return UriValidationResult.Valid(trimmed)
    }

    private fun validateCustomAppUri(
        scheme: String,
        trimmed: String,
        afterColon: String
    ): UriValidationResult {
        if (afterColon.startsWith("//")) {
            val rest = afterColon.substring(2)
            val beforeQuery = rest.substringBefore('?').substringBefore('#')
            if (beforeQuery.isBlank() || beforeQuery.any { it.isWhitespace() }) {
                return UriValidationResult.Invalid("Enter a target after '$scheme://'")
            }
        } else {
            val firstPart = afterColon.substringBefore('?').substringBefore('#')
            if (firstPart.isBlank() || firstPart.any { it.isWhitespace() }) {
                return UriValidationResult.Invalid("Enter a target after '$scheme:'")
            }
        }
        return UriValidationResult.Valid(trimmed)
    }
}
