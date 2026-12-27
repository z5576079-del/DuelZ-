package com.lightwars.ar

import android.content.Context
import android.net.wifi.WifiManager
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

const val GAME_PORT = 47820
const val BEACON_PORT = 47821
const val MAX_PLAYERS = 6
/** Penanda beacon; pengirim dan pendengar harus memakai yang sama. */
const val BEACON_TAG = "DUELZ2"

/** Pesan masuk. `from` = id koneksi di sisi host, selalu 0 di sisi klien. */
class NetMsg(val from: Int, val line: String)

/** Satu koneksi TCP berbasis baris teks. */
class Conn(
    private val socket: Socket,
    val id: Int,
    private val inbox: ConcurrentLinkedQueue<NetMsg>,
    private val onGone: (Conn) -> Unit
) {
    private val outQ = LinkedBlockingQueue<String>()

    @Volatile
    var closed = false
    var playerId = -1

    fun start() {
        try {
            socket.tcpNoDelay = true
        } catch (e: Exception) {
            // abaikan
        }
        thread(isDaemon = true, name = "net-w$id") {
            try {
                val o = socket.getOutputStream()
                while (!closed) {
                    val l = outQ.poll(200, TimeUnit.MILLISECONDS) ?: continue
                    o.write((l + "\n").toByteArray())
                    o.flush()
                }
            } catch (e: Exception) {
                gone()
            }
        }
        thread(isDaemon = true, name = "net-r$id") {
            try {
                val r = BufferedReader(InputStreamReader(socket.getInputStream()))
                while (!closed) {
                    val l = r.readLine() ?: break
                    inbox.add(NetMsg(id, l))
                }
            } catch (e: Exception) {
                // putus
            }
            gone()
        }
    }

    private fun gone() {
        if (closed) return
        close()
        onGone(this)
    }

    fun send(line: String) {
        if (!closed) outQ.offer(line)
    }

    fun close() {
        closed = true
        try {
            socket.close()
        } catch (e: Exception) {
            // abaikan
        }
    }
}

/** Sisi host: menerima sampai 3 klien. */
class NetHost(private val inbox: ConcurrentLinkedQueue<NetMsg>) {
    @Volatile
    private var stopped = false
    private var server: ServerSocket? = null
    val conns = ConcurrentHashMap<Int, Conn>()
    private var nextId = 1

    fun start(onError: (String) -> Unit) {
        thread(isDaemon = true, name = "net-accept") {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(GAME_PORT))
                server = ss
                while (!stopped) {
                    val s = ss.accept()
                    if (conns.size >= MAX_PLAYERS - 1) {
                        try {
                            s.getOutputStream().write("FULL\n".toByteArray())
                            s.close()
                        } catch (e: Exception) {
                            // abaikan
                        }
                        continue
                    }
                    val id = nextId++
                    val c = Conn(s, id, inbox) { gone ->
                        conns.remove(gone.id)
                        if (!stopped) inbox.add(NetMsg(gone.id, "#LEFT"))
                    }
                    conns[id] = c
                    c.start()
                    inbox.add(NetMsg(id, "#JOIN"))
                }
            } catch (e: Exception) {
                if (!stopped) onError(e.message ?: "tidak bisa membuka room")
            }
        }
    }

    fun sendTo(id: Int, line: String) {
        conns[id]?.send(line)
    }

    fun broadcast(line: String) {
        for (c in conns.values) c.send(line)
    }

    fun kick(id: Int) {
        conns[id]?.close()
        conns.remove(id)
    }

    fun stop() {
        stopped = true
        try {
            server?.close()
        } catch (e: Exception) {
            // abaikan
        }
        for (c in conns.values) c.close()
        conns.clear()
    }
}

/** Sisi klien. */
class NetClient(private val inbox: ConcurrentLinkedQueue<NetMsg>) {
    @Volatile
    private var stopped = false
    private var conn: Conn? = null

    fun connect(ip: String) {
        thread(isDaemon = true, name = "net-connect") {
            try {
                val s = Socket()
                s.connect(InetSocketAddress(ip, GAME_PORT), 5000)
                if (stopped) {
                    s.close()
                    return@thread
                }
                val c = Conn(s, 0, inbox) {
                    if (!stopped) inbox.add(NetMsg(0, "#CLOSED"))
                }
                conn = c
                c.start()
                inbox.add(NetMsg(0, "#CONNECTED"))
            } catch (e: Exception) {
                if (!stopped) inbox.add(NetMsg(0, "#ERROR " + (e.message ?: "gagal terhubung")))
            }
        }
    }

    fun send(line: String) {
        conn?.send(line)
    }

    fun stop() {
        stopped = true
        conn?.close()
    }
}

class RoomInfo(
    val ip: String,
    val name: String,
    val players: Int,
    val max: Int,
    val map: String,
    val inMatch: Boolean,
    val code: String
) {
    @Volatile
    var seen = System.currentTimeMillis()
}

/** Host memancarkan beacon UDP; pemain lain mendengarkan untuk menemukan room tanpa mengetik IP. */
class Discovery(private val ctx: Context) {
    @Volatile
    private var running = false
    private var lock: WifiManager.MulticastLock? = null
    val rooms = ConcurrentHashMap<String, RoomInfo>()

    private fun acquireLock() {
        try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val l = wm.createMulticastLock("duelz")
            l.setReferenceCounted(false)
            l.acquire()
            lock = l
        } catch (e: Exception) {
            // abaikan
        }
    }

    private fun releaseLock() {
        try {
            lock?.release()
        } catch (e: Exception) {
            // abaikan
        }
        lock = null
    }

    fun listen() {
        if (running) return
        running = true
        acquireLock()
        thread(isDaemon = true, name = "beacon-listen") {
            var sock: DatagramSocket? = null
            try {
                sock = DatagramSocket(null)
                sock.reuseAddress = true
                sock.bind(InetSocketAddress(BEACON_PORT))
                sock.soTimeout = 500
                val buf = ByteArray(512)
                while (running) {
                    try {
                        val pk = DatagramPacket(buf, buf.size)
                        sock.receive(pk)
                        val txt = String(pk.data, 0, pk.length)
                        val f = txt.split('|')
                        if (f.size >= 7 && f[0] == BEACON_TAG) {
                            val ip = pk.address.hostAddress ?: continue
                            rooms[ip] = RoomInfo(ip, f[1], f[2].toInt(), f[3].toInt(), f[4], f[5] == "1", f[6])
                        }
                    } catch (e: SocketTimeoutException) {
                        // lanjut
                    } catch (e: NumberFormatException) {
                        // paket asing
                    }
                }
            } catch (e: Exception) {
                // abaikan
            } finally {
                try {
                    sock?.close()
                } catch (e: Exception) {
                    // abaikan
                }
            }
        }
    }

    /** Daftar room yang masih aktif dalam 4 detik terakhir. */
    fun live(): List<RoomInfo> {
        val now = System.currentTimeMillis()
        val out = ArrayList<RoomInfo>()
        for (r in rooms.values) {
            if (now - r.seen < 4000) out.add(r) else rooms.remove(r.ip)
        }
        out.sortBy { it.name }
        return out
    }

    private var beaconThread: Thread? = null

    @Volatile
    private var beaconText = ""

    fun setBeacon(text: String) {
        beaconText = text
    }

    fun startBeacon() {
        if (beaconThread != null) return
        running = true
        acquireLock()
        beaconThread = thread(isDaemon = true, name = "beacon-send") {
            var sock: DatagramSocket? = null
            try {
                sock = DatagramSocket()
                sock.broadcast = true
                while (running) {
                    val data = beaconText.toByteArray()
                    for (addr in broadcastAddresses()) {
                        try {
                            sock.send(DatagramPacket(data, data.size, addr, BEACON_PORT))
                        } catch (e: Exception) {
                            // satu antarmuka gagal tidak masalah
                        }
                    }
                    Thread.sleep(1000)
                }
            } catch (e: Exception) {
                // abaikan
            } finally {
                try {
                    sock?.close()
                } catch (e: Exception) {
                    // abaikan
                }
            }
        }
    }

    private fun broadcastAddresses(): List<InetAddress> {
        val out = ArrayList<InetAddress>()
        try {
            for (ni in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp || ni.isLoopback) continue
                for (ia in ni.interfaceAddresses) {
                    val b = ia.broadcast
                    if (b != null) out.add(b)
                }
            }
        } catch (e: Exception) {
            // abaikan
        }
        try {
            out.add(InetAddress.getByName("255.255.255.255"))
        } catch (e: Exception) {
            // abaikan
        }
        return out
    }

    fun stop() {
        running = false
        beaconThread = null
        releaseLock()
        rooms.clear()
    }
}

object NetUtil {
    /** Alamat IPv4 Wi-Fi atau hotspot perangkat ini. */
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
