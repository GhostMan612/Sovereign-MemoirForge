// As Above, So Below. As Within, So Without.
// The Future Dictates the Past and the Past is Always Present.

package com.sovereign.memoirforge.ui

import java.net.URI
import java.util.Locale

object DeepLinkDestination {
    fun fromUri(uri: String?): String? = runCatching {
        val parsed = URI(uri ?: return null)
        if (!parsed.scheme.equals("memoirforge", ignoreCase = true) ||
            !parsed.path.isNullOrEmpty() && parsed.path != "/" || parsed.userInfo != null) return null
        when (parsed.host?.lowercase(Locale.ROOT)) {
            "orb" -> "Orb"
            "vault" -> "Vault"
            "manuscript" -> "Manuscript"
            "settings", "persona" -> "Settings"
            else -> null
        }
    }.getOrNull()
}
