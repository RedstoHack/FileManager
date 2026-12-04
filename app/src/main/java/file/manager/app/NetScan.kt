package file.manager.app

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

class Subnet(val self: String, val ips: List<String>)

object NetScan {
    private fun toStr(v: Int): String =
        "${(v ushr 24) and 0xFF}.${(v ushr 16) and 0xFF}.${(v ushr 8) and 0xFF}.${v and 0xFF}"

    private fun ipLong(ip: String): Long =
        ip.split('.').fold(0L) { acc, part -> acc * 256 + (part.toLongOrNull() ?: 0L) }

    fun subnet(ctx: Context): Subnet? {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return null
        val lp = cm.getLinkProperties(net) ?: return null
        val la = lp.linkAddresses.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }
            ?: return null
        val b = la.address.address
        val ip = ((b[0].toInt() and 0xFF) shl 24) or ((b[1].toInt() and 0xFF) shl 16) or
            ((b[2].toInt() and 0xFF) shl 8) or (b[3].toInt() and 0xFF)
        val prefix = la.prefixLength.coerceIn(24, 30)
        val mask = -1 shl (32 - prefix)
        val network = ip and mask
        val count = 1 shl (32 - prefix)
        val ips = (1 until count - 1).map { network + it }.filter { it != ip }.map { toStr(it) }
        return Subnet(toStr(ip), ips)
    }

    private fun probe(ip: String, port: Int): Boolean = try {
        Socket().use {
            it.connect(InetSocketAddress(ip, port), 500)
            true
        }
    } catch (e: Exception) {
        false
    }

    private fun resolveName(ip: String): String? = try {
        InetAddress.getByName(ip).canonicalHostName.takeIf { it != ip }
    } catch (e: Exception) {
        null
    }

    /** Port-scans the subnet for SMB (445), SFTP (22) and FTP (21). */
    fun scan(sub: Subnet): Flow<ScanEvent> = channelFlow {
        val sem = Semaphore(64)
        val done = AtomicInteger(0)
        val total = sub.ips.size.coerceAtLeast(1)
        for (ip in sub.ips) {
            launch(Dispatchers.IO) {
                sem.withPermit {
                    val smb = probe(ip, 445)
                    val sftp = probe(ip, 22)
                    val ftp = probe(ip, 21)
                    if (smb || sftp || ftp) {
                        send(ScanEvent.Found(Host(ip, resolveName(ip), smb, sftp, ftp, ipLong(ip))))
                    }
                }
                send(ScanEvent.Progress(done.incrementAndGet().toFloat() / total))
            }
        }
    }
}
