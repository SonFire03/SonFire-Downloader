package fr.sonfire.downloader.domain

import fr.sonfire.downloader.network.TorTransport
import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import java.io.DataInputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class TorTransportTest {
    @Test fun routesOnlyOnionHosts() {
        assertTrue(TorTransport.isOnion("http://example.onion/media.gif"))
        assertTrue(TorTransport.isOnion("https://EXAMPLE.ONION./media.mp4"))
        assertFalse(TorTransport.isOnion("https://example.onion.evil.test/media"))
        assertFalse(TorTransport.isOnion("https://example.com/?next=example.onion"))
    }

    @Test fun socksFixtureReceivesDomainWithoutLocalDns() {
        val executor = Executors.newSingleThreadExecutor()
        ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 5000
            val received = executor.submit<String> {
                server.accept().use { socket ->
                    socket.soTimeout = 5000
                    val input = DataInputStream(socket.getInputStream())
                    val output = socket.getOutputStream()
                    check(input.readUnsignedByte() == 5)
                    val methods = ByteArray(input.readUnsignedByte()); input.readFully(methods)
                    output.write(byteArrayOf(5, 0)); output.flush()
                    check(input.readUnsignedByte() == 5)
                    check(input.readUnsignedByte() == 1)
                    input.readUnsignedByte()
                    check(input.readUnsignedByte() == 3) // domaine, pas IP résolue localement
                    val domain = ByteArray(input.readUnsignedByte()); input.readFully(domain)
                    input.readUnsignedShort()
                    output.write(byteArrayOf(5, 0, 0, 1, 127, 0, 0, 1, 0, 80)); output.flush()
                    val reader = input.bufferedReader()
                    while (!reader.readLine().isNullOrEmpty()) { }
                    output.write("HTTP/1.1 200 OK\r\nContent-Length: 3\r\nContent-Type: image/gif\r\nConnection: close\r\n\r\nGIF".toByteArray())
                    output.flush()
                    String(domain)
                }
            }
            val client = TorTransport.client(server.localPort)
            try {
                client.newCall(TorTransport.request("http://fixture.onion/test.gif")).execute().use { response ->
                    assertEquals("GIF", response.body!!.string())
                }
                assertEquals("fixture.onion", received.get(6, TimeUnit.SECONDS))
            } finally { executor.shutdownNow(); client.connectionPool.evictAll() }
        }
    }

    @Test fun refusesUnavailableProxyWithoutFallback() {
        val port = ServerSocket(0).use { it.localPort }
        val client = TorTransport.client(port)
        try {
            client.newCall(TorTransport.request("http://fixture.onion/media.gif")).execute().close()
            fail("Un proxy absent doit faire échouer la requête")
        } catch (_: java.io.IOException) {
            assertEquals(java.net.Proxy.Type.SOCKS, client.proxy!!.type())
        } finally { client.connectionPool.evictAll() }
    }
    @Test fun engineProxyRequiresRemoteDnsAndJavaClientCannotResolveLocally() {
        assertTrue(TorTransport.PROXY_URL.startsWith("socks5h://"))
        val client = TorTransport.client(9050)
        assertEquals(java.net.Proxy.Type.SOCKS, client.proxy!!.type())
        assertThrows(java.net.UnknownHostException::class.java) { client.dns.lookup("fixture.onion") }
    }
}
