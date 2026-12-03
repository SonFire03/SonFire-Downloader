package fr.sonfire.downloader.domain

/** Validation Netscape ; ne conserve jamais les cookies d'autres plateformes. */
object InstagramCookies {
    fun requestHeader(text: String, url: String, nowSeconds: Long = System.currentTimeMillis() / 1000): String {
        val uri = java.net.URI(url)
        if (uri.scheme != "https") return ""
        val host = uri.host?.lowercase() ?: return ""
        val path = uri.path.ifBlank { "/" }
        return text.lineSequence().filter { !it.startsWith('#') || it.startsWith("#HttpOnly_") }.mapNotNull { line ->
            val row = line.removePrefix("#HttpOnly_").split('\t')
            if (row.size != 7) return@mapNotNull null
            val domain = row[0].removePrefix(".").lowercase()
            val domainMatches = host == domain || (row[1] == "TRUE" && host.endsWith(".$domain"))
            val pathMatches = path == row[2] || (path.startsWith(row[2]) && (row[2].endsWith('/') || path.getOrNull(row[2].length) == '/'))
            val expiry = row[4].toLongOrNull() ?: return@mapNotNull null
            if (!domainMatches || !pathMatches || (expiry != 0L && expiry <= nowSeconds)) return@mapNotNull null
            if (!row[5].matches(Regex("[A-Za-z0-9_!#$%&'*+.^`|~-]+")) || row[6].any { it.isISOControl() || it == ';' }) return@mapNotNull null
            "${row[5]}=${row[6]}"
        }.joinToString("; ")
    }
    fun filter(text: String, nowSeconds: Long = System.currentTimeMillis() / 1000, platform: SessionPlatform = SessionPlatform.INSTAGRAM): String {
        require(text.length <= 512_000) { "Fichier trop volumineux" }
        require(text.lineSequence().firstOrNull()?.trim() in setOf("# Netscape HTTP Cookie File", "# HTTP Cookie File")) { "Format Netscape requis" }
        val rows = text.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() && (!it.startsWith('#') || it.startsWith("#HttpOnly_")) }
            .mapNotNull { line ->
                val fields = line.removePrefix("#HttpOnly_").split('\t')
                require(fields.size == 7) { "Ligne de cookies invalide" }
                val domain = fields[0].removePrefix(".").lowercase()
                if (!platform.allowsDomain(domain)) return@mapNotNull null
                require(fields[1] in setOf("TRUE", "FALSE") && fields[3] in setOf("TRUE", "FALSE"))
                require(fields[2].startsWith('/'))
                val expiry = fields[4].toLongOrNull() ?: error("Expiration invalide")
                if (expiry != 0L && expiry <= nowSeconds) return@mapNotNull null
                require(fields[5].isNotBlank() && fields[6].none { it.isISOControl() })
                line
            }.toList()
        require(rows.any { it.removePrefix("#HttpOnly_").split('\t').let { row -> row[5] in platform.sessionNames && row[6].isNotBlank() } }) { "Session absente ou expirée" }
        return "# Netscape HTTP Cookie File\n" + rows.joinToString("\n") + "\n"
    }
}
