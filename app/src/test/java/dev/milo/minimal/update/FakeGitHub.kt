package dev.milo.minimal.update

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import org.junit.rules.ExternalResource

/** A local HTTP server with one release; each request closes its connection. */
class FakeGitHub : ExternalResource() {
    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val address = "http://127.0.0.1:${server.localPort}"
    private val open = CopyOnWriteArrayList<Socket>()
    val latestUrl = "$address/latest"

    /** The paths asked for so far. */
    val requests = CopyOnWriteArrayList<String>()

    var status = 200
    var apk = ByteArray(200_000) { it.toByte() }
    var apkBytes = apk.size
    var release = releaseJson("v0.1.2")

    /** The path whose requests get half an answer and then nothing. */
    @Volatile
    var hangsAt: String? = null

    fun releaseJson(tag: String, asset: String = "minimal.apk", bytes: Int = apkBytes) =
        """{"tag_name":"$tag","draft":false,"assets":[{"name":"$asset","size":$bytes,"browser_download_url":"$address/minimal.apk"}]}"""

    private val answering = thread(start = false, isDaemon = true) {
        while (!server.isClosed) runCatching { answer(server.accept()) }
    }

    override fun before() = answering.start()

    /** Breaks off the answers that hang. */
    fun hangUp() = open.forEach(Socket::close)

    override fun after() {
        server.close()
        hangUp()
        answering.join(5_000)
    }

    fun close() = after()

    private fun answer(socket: Socket) {
        open += socket
        val lines = socket.getInputStream().bufferedReader()
        val path = lines.readLine().split(" ")[1]
        while (lines.readLine().isNotEmpty()) Unit
        requests += path
        val body = if (path == "/latest") release.encodeToByteArray() else apk
        val size = if (path == "/latest") body.size else apkBytes
        val hangs = path == hangsAt
        socket.getOutputStream().run {
            write("HTTP/1.1 $status Status\r\nContent-Length: $size\r\nConnection: close\r\n\r\n".encodeToByteArray())
            write(if (hangs) body.copyOf(body.size / 2) else body)
            flush()
        }
        if (!hangs) socket.close()
    }
}
