package fr.sonfire.downloader.domain

object MediaErrors {
    fun code(raw: String?): String {
        val text = raw.orEmpty().lowercase()
        return when {
            "no status found" in text || "tweet does not exist" in text || "tweet unavailable" in text -> "POST_UNAVAILABLE"
            "syndication endpoint returned empty" in text -> "EMPTY_SYNDICATION"
            "no video" in text || "not a video" in text -> "NO_VIDEO"
            "unsupported url" in text -> "UNSUPPORTED_LINK"
            "429" in text || "rate-limit" in text -> "RATE_LIMIT"
            "login" in text || "authenticate" in text || "401" in text -> "AUTH_REQUIRED"
            "403" in text -> "HTTP_403"
            "404" in text -> "HTTP_404"
            "json" in text || "extract" in text || "graphql" in text -> "EXTRACTION_FAILED"
            "timed out" in text || "timeout" in text -> "TIMEOUT"
            else -> "ENGINE_FAILED"
        }
    }
    fun message(raw: String?): String {
        val text = raw.orEmpty().lowercase()
        return when {
            "no status found" in text || "tweet does not exist" in text || "tweet unavailable" in text -> "X n’a pas renvoyé cette publication. Elle peut être inaccessible avec cette session ou indisponible."
            "no video" in text || "not a video" in text -> "Aucune vidéo trouvée dans cette publication. Elle peut contenir uniquement des photos, encore non prises en charge pour X."
            "unsupported url" in text -> "Ce type de lien n’est pas encore pris en charge. Essayez le lien complet de la publication."
            "certain audiences" in text || "login required" in text || "rate-limit" in text -> "Accès limité par la plateforme : connexion requise, restriction d’audience ou limite de requêtes possible."
            "403" in text -> "La source refuse l’accès au média. Réessayez plus tard ou vérifiez que le contenu est public."
            "404" in text -> "Le média est introuvable ou son lien a expiré. Analysez à nouveau le lien."
            "no space" in text || "enospc" in text -> "Espace de stockage insuffisant. Libérez de la place avant de relancer."
            "timed out" in text || "timeout" in text -> "La connexion a expiré. Vérifiez le réseau puis relancez."
            "unable to resolve" in text || "unknownhost" in text -> "Serveur injoignable. Vérifiez votre connexion Internet."
            "requested format" in text -> "Le format choisi n’est plus disponible. Analysez à nouveau le lien."
            else -> "Le média n’a pas pu être récupéré. Vérifiez le lien et mettez le moteur à jour dans les réglages."
        }
    }
}
