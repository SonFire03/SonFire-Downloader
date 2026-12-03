package fr.sonfire.downloader.network

enum class TorCheck { CONFIRMED, NOT_TOR, UNAVAILABLE }

object TorDiagnostic {
    fun parse(body: String): TorCheck {
        val value = com.google.gson.JsonParser.parseString(body).asJsonObject.get("IsTor")
        return if (value?.isJsonPrimitive == true && value.asJsonPrimitive.isBoolean) {
            if (value.asBoolean) TorCheck.CONFIRMED else TorCheck.NOT_TOR
        } else TorCheck.UNAVAILABLE
    }
    fun check(): TorCheck = runCatching {
        TorTransport.http.newCall(TorTransport.request("https://check.torproject.org/api/ip")).execute().use { response ->
            if (!response.isSuccessful) return@use TorCheck.UNAVAILABLE
            val stream = response.body?.byteStream() ?: return@use TorCheck.UNAVAILABLE
            val bytes = ByteArray(16_385)
            var count = 0
            while (count < bytes.size) {
                val size = stream.read(bytes, count, bytes.size - count)
                if (size < 0) break
                count += size
            }
            if (count == bytes.size) TorCheck.UNAVAILABLE else parse(String(bytes, 0, count))
        }
    }.getOrDefault(TorCheck.UNAVAILABLE)
}
