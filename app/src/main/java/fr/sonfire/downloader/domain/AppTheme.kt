package fr.sonfire.downloader.domain

enum class AppTheme {
    SONFIRE, AMOLED, OCEAN, EMERALD, EMBER, ROSE, LIGHT;
    companion object {
        fun restore(value: String?): AppTheme = entries.firstOrNull { it.name == value } ?: SONFIRE
    }
}
