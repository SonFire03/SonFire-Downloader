package fr.sonfire.downloader.domain

import kotlinx.coroutines.CancellationException

/** Une sortie JSON vide ou sans média est aussi un échec d’analyse. */
object EngineAnalysisFallback {
    fun analyze(source: String, allowSyndication: Boolean, execute: (Boolean) -> String): List<MediaPreview> {
        try {
            return EngineMediaList.parse(execute(false), source, false)
        } catch (cancel: CancellationException) { throw cancel }
        catch (primary: Exception) {
            if (!allowSyndication) throw primary
            try {
                return EngineMediaList.parse(execute(true), source, true)
            } catch (cancel: CancellationException) { throw cancel }
            catch (alternative: Exception) {
                throw EngineAnalysisFailure(SafeEngineDiagnostic.redact(primary.message), SafeEngineDiagnostic.redact(alternative.message))
            }
        }
    }
}
