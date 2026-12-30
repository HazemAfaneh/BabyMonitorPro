package com.hazemafaneh.babymonitorpro.discovery

import com.hazemafaneh.babymonitorpro.capture.localIpv4Addresses
import com.hazemafaneh.babymonitorpro.core.Bmp
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.jmdns.JmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceInfo
import javax.jmdns.ServiceListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

actual fun createAdvertiser(): CameraAdvertiser? = JmDnsAdvertiser()

actual fun createBrowser(): CameraBrowser? = JmDnsBrowser()

/** JmDNS binds to one interface, so it gets the same LAN address the pairing UI shows. */
private fun bindAddress(): InetAddress =
    localIpv4Addresses().firstOrNull()
        ?.let { runCatching { InetAddress.getByName(it) }.getOrNull() }
        ?: InetAddress.getLocalHost()

/**
 * JmDNS blocks: opening one probes the network and closing one waits several seconds for its
 * goodbyes to go out. The browser is started and stopped from the UI, so on the caller's
 * thread that was a window frozen for as long as it took to leave the search screen.
 *
 * One thread, so a start and the stop that follows it cannot overtake each other.
 */
private fun mdnsWorker(name: String): ExecutorService =
    Executors.newSingleThreadExecutor { task -> Thread(task, name).apply { isDaemon = true } }

private class JmDnsAdvertiser : CameraAdvertiser {

    private val worker = mdnsWorker("bmp-mdns-advertise")
    private var jmdns: JmDNS? = null

    override fun start(deviceName: String, port: Int) {
        worker.execute {
            close()
            runCatching {
                val instance = JmDNS.create(bindAddress())
                jmdns = instance
                val info = ServiceInfo.create(
                    Bmp.SERVICE_TYPE_LOCAL,
                    deviceName.ifBlank { "BabyMonitor Pro" },
                    port,
                    0,
                    0,
                    mapOf(
                        Bmp.TXT_NAME to deviceName,
                        Bmp.TXT_VERSION to Bmp.PROTOCOL_VERSION.toString(),
                    ),
                )
                instance.registerService(info)
            }
        }
    }

    override fun stop() = worker.execute(::close)

    private fun close() {
        runCatching {
            jmdns?.unregisterAllServices()
            jmdns?.close()
        }
        jmdns = null
    }
}

private class JmDnsBrowser : CameraBrowser {

    private val _cameras = MutableStateFlow<List<CameraEndpoint>>(emptyList())
    override val cameras: StateFlow<List<CameraEndpoint>> = _cameras.asStateFlow()

    private val worker = mdnsWorker("bmp-mdns-browse")
    private var jmdns: JmDNS? = null
    private var listener: ServiceListener? = null

    /** Service name to endpoint id; see the Android browser for why the names can differ. */
    private val resolvedIds = ConcurrentHashMap<String, String>()

    override fun start() {
        worker.execute {
            close()
            runCatching {
                val instance = JmDNS.create(bindAddress())
                jmdns = instance
                val serviceListener = object : ServiceListener {
                    override fun serviceAdded(event: ServiceEvent) {
                        // Added only carries the name; requesting the info triggers resolution.
                        instance.requestServiceInfo(event.type, event.name, RESOLVE_TIMEOUT_MILLIS)
                    }

                    override fun serviceRemoved(event: ServiceEvent) {
                        val gone = resolvedIds.remove(event.name)
                        _cameras.update { list ->
                            list.filterNot { it.id == gone || it.name == event.name }
                        }
                    }

                    override fun serviceResolved(event: ServiceEvent) {
                        val info = event.info ?: return
                        val host = info.inet4Addresses.firstOrNull()?.hostAddress ?: return
                        val endpoint = CameraEndpoint(
                            name = info.getPropertyString(Bmp.TXT_NAME)?.takeIf { it.isNotBlank() }
                                ?: event.name,
                            host = host,
                            port = info.port,
                            source = CameraEndpoint.Source.MDNS,
                        )
                        resolvedIds[event.name] = endpoint.id
                        _cameras.update { list ->
                            list.filterNot { it.id == endpoint.id } + endpoint
                        }
                    }
                }
                listener = serviceListener
                instance.addServiceListener(Bmp.SERVICE_TYPE_LOCAL, serviceListener)
            }
        }
    }

    override fun stop() {
        // A new browser is built for every search, so this one's thread goes with it.
        if (worker.isShutdown) return
        worker.execute(::close)
        worker.shutdown()
    }

    private fun close() {
        runCatching {
            listener?.let { jmdns?.removeServiceListener(Bmp.SERVICE_TYPE_LOCAL, it) }
            jmdns?.close()
        }
        listener = null
        jmdns = null
        resolvedIds.clear()
        _cameras.value = emptyList()
    }

    private companion object {
        const val RESOLVE_TIMEOUT_MILLIS = 3000L
    }
}
