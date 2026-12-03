package fr.sonfire.downloader.domain

object SafeEngineDiagnostic {
    fun redact(raw: String?): String {
        val lines = raw.orEmpty().lineSequence().filter { it.isNotBlank() }.takeLastLines(6)
        return lines.map { line ->
            if (Regex("cookie|token|password|authorization|sessionid|csrf|bearer", RegexOption.IGNORE_CASE).containsMatchIn(line)) {
                "[Ligne contenant une donnée de session masquée]"
            } else line
                .replace(Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE), "[adresse masquée]")
                .replace(Regex("(?:/data/|/storage/|/sdcard/|/home/)[^\\s]+"), "[chemin masqué]")
                .replace(Regex("[A-Za-z0-9_+/=-]{24,}"), "[valeur masquée]")
                .replace(Regex("\\b[0-9]{8,}\\b"), "[identifiant masqué]")
                .replace(Regex("@[A-Za-z0-9_]+"), "[compte masqué]")
                .take(240)
        }.joinToString("\n").take(1000).ifBlank { "Aucun détail fourni par le moteur." }
    }

    private fun Sequence<String>.takeLastLines(count: Int): List<String> {
        val buffer = java.util.ArrayDeque<String>()
        for (line in this) { buffer.addLast(line); if (buffer.size > count) buffer.removeFirst() }
        return buffer.toList()
    }
}

class EngineAnalysisFailure(val primary: String, val alternative: String) : Exception(primary + "\n" + alternative)
