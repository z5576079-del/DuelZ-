package com.lightwars.ar

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Koneksi TCP 1-lawan-1 lewat Wi-Fi yang sama.
 * Pesan berupa baris teks. Pesan status internal diawali '#'.
 */
class NetSession(private val inbox: ConcurrentLinkedQueue<String>) {
    @Volatile
    private var closed = false
    private var server: ServerSocket? = null
    private var socket: Socket? = null
    private val outQ = LinkedBlockingQueue<String>()

    private fun push(s: String) {
        if (!closed) inbox.add(s)
    }

    fun host(port: Int) {
        thread(isDaemon = true, name = "net-host") {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(port))
                server = ss
                if (closed) {
                    ss.close()
                    return@thread
                }
                val s = ss.accept()
                attach(s)
            } catch (e: Exception) {
                push("#ERROR " + (e.message ?: "host gagal"))
            }
        }
    }

    fun join(ip: String, port: Int) {
        thread(isDaemon = true, name = "net-join") {
            try {
                val s = Socket()
                s.connect(InetSocketAddress(ip, port), 6000)
                attach(s)
            } catch (e: Exception) {
                push("#ERROR Tidak bisa terhubung: " + (e.message ?: ""))
            }
        }
    }

    private fun attach(s: Socket) {
        if (closed) {
            s.close()
            return
        }
        s.tcpNoDelay = true
        socket = s
        push("#CONNECTED")
        thread(isDaemon = true, name = "net-write") {
            try {
                val out = s.getOutputStream()
                while (!closed) {
                    val line = outQ.poll(200, TimeUnit.MILLISECONDS) ?: continue
                    out.write((line + "\n").toByteArray())
                    out.flush()
                }
            } catch (e: Exception) {
                push("#DISCONNECTED")
            }
        }
        try {
            val r = BufferedReader(InputStreamReader(s.getInputStream()))
            while (true) {
                val line = r.readLine() ?: break
                push(line)
            }
        } catch (e: Exception) {
            // putus
        }
        push("#DISCONNECTED")
    }

    fun send(line: String) {
        if (!closed) outQ.offer(line)
    }

    fun close() {
        closed = true
        try { socket?.close() } catch (e: Exception) { }
        try { server?.close() } catch (e: Exception) { }
        outQ.clear()
    }
}

object NetUtil {
    /** Alamat IPv4 Wi-Fi/hotspot perangkat ini (untuk ditunjukkan ke pemain lawan). */
    fun localIp(): String {
        var fallback: String? = null
        try {
            for (ni in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp || ni.isLoopback) continue
                for (a in Collections.list(ni.inetAddresses)) {
                    if (a is Inet4Address && !a.isLoopbackAddress) {
                        val ip = a.hostAddress ?: continue
                        val n = ni.name.lowercase()
                        if (n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("swlan") || n.startsWith("eth")) {
                            return ip
                        }
                        if (fallback == null) fallback = ip
                    }
                }
            }
        } catch (e: Exception) {
            // abaikan
        }
        return fallback ?: "?"
    }
}
