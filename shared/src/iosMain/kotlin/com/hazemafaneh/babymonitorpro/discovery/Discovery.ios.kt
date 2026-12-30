package com.hazemafaneh.babymonitorpro.discovery

import com.hazemafaneh.babymonitorpro.core.Bmp
import com.hazemafaneh.babymonitorpro.core.CameraEndpoint
import com.hazemafaneh.babymonitorpro.core.isLinkLocalIpv4
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.readBytes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import platform.Foundation.NSData
import platform.Foundation.NSNetService
import platform.Foundation.NSNetServiceBrowser
import platform.Foundation.NSNetServiceBrowserDelegateProtocol
import platform.Foundation.NSNetServiceDelegateProtocol
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Bonjour through NSNetService rather than Network.framework's NWBrowser.
 *
 * NWBrowser is the modern API but its Kotlin/Native surface is raw C with dispatch blocks;
 * NSNetService exposes the same mDNS responder through delegates that map cleanly onto
 * Kotlin, and it is still the shortest correct path for a service this simple.
 *
 * Requires NSLocalNetworkUsageDescription and NSBonjourServices in Info.plist — without
 * them iOS silently returns nothing.
 */
actual fun createAdvertiser(): CameraAdvertiser? = IosAdvertiser()

actual fun createBrowser(): CameraBrowser? = IosBrowser()

private const val LOCAL_DOMAIN = "local."

private class IosAdvertiser : CameraAdvertiser {

    private var service: NSNetService? = null

    @OptIn(ExperimentalForeignApi::class)
    override fun start(deviceName: String, port: Int) {
        stop()
        val published = NSNetService(
            domain = LOCAL_DOMAIN,
            type = "${Bmp.SERVICE_TYPE}.",
            name = deviceName.ifBlank { "BabyMonitor Pro" },
            port = port,
        )
        val txt = mapOf<Any?, Any?>(
            Bmp.TXT_NAME to deviceName.toNSData(),
            Bmp.TXT_VERSION to Bmp.PROTOCOL_VERSION.toString().toNSData(),
        )
        published.setTXTRecordData(NSNetService.dataFromTXTRecordDictionary(txt))
        // On the main queue. NSNetService works off the run loop of the thread that publishes
        // it, and a restart — a viewer changing the picture size, the "try another port"
        // button — arrives on a background thread that has none: the camera came back up and
        // was never announced again.
        service = published
        dispatch_async(dispatch_get_main_queue()) { published.publish() }
    }

    override fun stop() {
        val current = service ?: return
        service = null
        dispatch_async(dispatch_get_main_queue()) { current.stop() }
    }
}

private class IosBrowser : CameraBrowser {

    private val _cameras = MutableStateFlow<List<CameraEndpoint>>(emptyList())
    override val cameras: StateFlow<List<CameraEndpoint>> = _cameras.asStateFlow()

    // Strong references: NSNetService drops resolution the moment nothing retains it.
    private val pending = mutableListOf<NSNetService>()
    private val browser = NSNetServiceBrowser()

    /** Service name to endpoint id; see the Android browser for why the names can differ. */
    private val resolvedIds = mutableMapOf<String, String>()

    private val delegate = object : NSObject(),
        NSNetServiceBrowserDelegateProtocol,
        NSNetServiceDelegateProtocol {

        @ObjCSignatureOverride
        override fun netServiceBrowser(
            browser: NSNetServiceBrowser,
            didFindService: NSNetService,
            moreComing: Boolean,
        ) {
            didFindService.delegate = this
            pending += didFindService
            didFindService.resolveWithTimeout(RESOLVE_TIMEOUT_SECONDS)
        }

        @ObjCSignatureOverride
        override fun netServiceBrowser(
            browser: NSNetServiceBrowser,
            didRemoveService: NSNetService,
            moreComing: Boolean,
        ) {
            val name = didRemoveService.name
            val gone = resolvedIds.remove(name)
            _cameras.update { list -> list.filterNot { it.id == gone || it.name == name } }
            pending.remove(didRemoveService)
        }

        override fun netServiceDidResolveAddress(sender: NSNetService) {
            // The address, as the other platforms report it. By its ".local" name the same
            // camera was a second row beside the one the address sweep finds, and this device
            // could not recognise itself. The name still works when there is no address.
            val host = sender.lanAddress() ?: sender.hostName?.trimEnd('.') ?: return
            val txt = sender.TXTRecordData()?.let { NSNetService.dictionaryFromTXTRecordData(it) }

            val endpoint = CameraEndpoint(
                name = txt.stringFor(Bmp.TXT_NAME) ?: sender.name,
                host = host,
                port = sender.port.toInt(),
                source = CameraEndpoint.Source.MDNS,
            )
            resolvedIds[sender.name] = endpoint.id
            _cameras.update { list -> list.filterNot { it.id == endpoint.id } + endpoint }
        }

        override fun netService(sender: NSNetService, didNotResolve: Map<Any?, *>) {
            pending.remove(sender)
        }
    }

    override fun start() {
        stop()
        browser.delegate = delegate
        browser.searchForServicesOfType("${Bmp.SERVICE_TYPE}.", LOCAL_DOMAIN)
    }

    override fun stop() {
        browser.stop()
        pending.clear()
        resolvedIds.clear()
        _cameras.value = emptyList()
    }

    private companion object {
        const val RESOLVE_TIMEOUT_SECONDS = 4.0
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun String.toNSData(): NSData =
    NSString.create(string = this).dataUsingEncoding(NSUTF8StringEncoding) ?: NSData()

@OptIn(ExperimentalForeignApi::class)
private fun Map<Any?, *>?.stringFor(key: String): String? {
    val data = this?.get(key) as? NSData ?: return null
    return NSString.create(data = data, encoding = NSUTF8StringEncoding) as String?
}

@OptIn(ExperimentalForeignApi::class)
private fun NSNetService.lanAddress(): String? = addresses.orEmpty()
    .mapNotNull { data ->
        val address = data as? NSData ?: return@mapNotNull null
        val bytes = address.bytes ?: return@mapNotNull null
        Lan.ipv4Of(bytes.readBytes(address.length.toInt()))
    }
    .firstOrNull { Lan.isLanAddress(it) && !isLinkLocalIpv4(it) }
