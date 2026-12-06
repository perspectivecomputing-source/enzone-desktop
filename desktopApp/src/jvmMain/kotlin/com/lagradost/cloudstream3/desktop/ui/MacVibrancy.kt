package com.lagradost.cloudstream3.desktop.ui

import androidx.compose.ui.awt.ComposeWindow
import com.lagradost.cloudstream3.desktop.debug.DesktopDebugLog
import com.sun.jna.Function
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import java.awt.Component
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import javax.swing.SwingUtilities

/**
 * Installs an [NSVisualEffectView] behind the left nav rail only.
 *
 * IMPORTANT: never span the full window. Any Compose transparency (LazyRow holes,
 * failed images, elevation bugs) would otherwise show this frosted grey slab
 * on top of Home content — looking like a blank overlay blocking the UI.
 */
object MacVibrancy {
    // NSVisualEffectView.Material.underWindowBackground / sidebar
    private const val MATERIAL_SIDEBAR = 7

    // NSVisualEffectView.BlendingMode.behindWindow
    private const val BLEND_BEHIND_WINDOW = 0

    // NSVisualEffectView.State.active
    private const val STATE_ACTIVE = 1

    // Height-only autoresize — width stays sidebar-sized.
    private const val FLEX_HEIGHT = 16

    @Volatile
    private var installedFor: Int? = null

    private var effectView: Pointer? = null
    private var resizeListener: ComponentAdapter? = null

    fun install(window: ComposeWindow, attempt: Int = 0) {
        if (!WindowChrome.isMacOs) return
        val apply = Runnable {
            runCatching {
                if (installedFor == System.identityHashCode(window) && effectView != null) {
                    syncFrame(window)
                    return@runCatching
                }

                val nsWindow = NsWindow.resolve(window)
                if (nsWindow == null || nsWindow == Pointer.NULL) {
                    if (attempt < 12) {
                        DesktopDebugLog.warn(
                            "vibrancy",
                            "NSWindow not ready (attempt ${attempt + 1}), retrying"
                        )
                        javax.swing.Timer(150) { install(window, attempt + 1) }
                            .apply { isRepeats = false; start() }
                    } else {
                        DesktopDebugLog.warn("vibrancy", "NSWindow pointer unavailable")
                    }
                    return@runCatching
                }

                tearDownListener(window)
                removeOldEffectViews(nsWindow)

                ObjC.msgVoid(nsWindow, ObjC.sel("setOpaque:"), 0)
                val clear = ObjC.msgPtr(ObjC.cls("NSColor"), ObjC.sel("clearColor"))
                if (clear != null) {
                    ObjC.msgVoid(nsWindow, ObjC.sel("setBackgroundColor:"), clear)
                }

                // Force dark vibrancy so the rail never paints as light grey glass.
                runCatching {
                    val dark = ObjC.msgPtr(
                        ObjC.cls("NSAppearance"),
                        ObjC.sel("appearanceNamed:"),
                        nsString("NSAppearanceNameDarkAqua")
                    )
                    if (dark != null && dark != Pointer.NULL) {
                        ObjC.msgVoid(nsWindow, ObjC.sel("setAppearance:"), dark)
                    }
                }

                val contentView = ObjC.msgPtr(nsWindow, ObjC.sel("contentView"))
                if (contentView == null || contentView == Pointer.NULL) {
                    DesktopDebugLog.warn("vibrancy", "contentView unavailable")
                    return@runCatching
                }

                val rect = sidebarRect(window)
                val alloc = ObjC.msgPtr(ObjC.cls("NSVisualEffectView"), ObjC.sel("alloc"))
                if (alloc == null || alloc == Pointer.NULL) {
                    DesktopDebugLog.warn("vibrancy", "NSVisualEffectView alloc failed")
                    return@runCatching
                }
                val view = ObjC.msgPtr(alloc, ObjC.sel("initWithFrame:"), rect)
                if (view == null || view == Pointer.NULL) {
                    DesktopDebugLog.warn("vibrancy", "NSVisualEffectView init failed")
                    return@runCatching
                }

                ObjC.msgVoid(view, ObjC.sel("setMaterial:"), MATERIAL_SIDEBAR)
                ObjC.msgVoid(view, ObjC.sel("setBlendingMode:"), BLEND_BEHIND_WINDOW)
                ObjC.msgVoid(view, ObjC.sel("setState:"), STATE_ACTIVE)
                ObjC.msgVoid(view, ObjC.sel("setAutoresizingMask:"), FLEX_HEIGHT)
                runCatching { ObjC.msgVoid(view, ObjC.sel("setWantsLayer:"), 1) }
                runCatching {
                    val dark = ObjC.msgPtr(
                        ObjC.cls("NSAppearance"),
                        ObjC.sel("appearanceNamed:"),
                        nsString("NSAppearanceNameDarkAqua")
                    )
                    if (dark != null && dark != Pointer.NULL) {
                        ObjC.msgVoid(view, ObjC.sel("setAppearance:"), dark)
                    }
                }

                // Always insert at the back — never above Skiko.
                ObjC.msgVoid(contentView, ObjC.sel("addSubview:positioned:relativeTo:"), view, 1, Pointer.NULL)

                effectView = view
                installedFor = System.identityHashCode(window)
                val listener = object : ComponentAdapter() {
                    override fun componentResized(e: ComponentEvent?) = syncFrame(window)
                    override fun componentShown(e: ComponentEvent?) = syncFrame(window)
                }
                resizeListener = listener
                window.addComponentListener(listener)
                syncFrame(window)
                // Layout often finishes after first attach — one delayed re-sync is enough.
                javax.swing.Timer(300) {
                    syncFrame(window)
                    val r = sidebarRect(window)
                    DesktopDebugLog.info(
                        "vibrancy",
                        "sidebar frame synced ${r.width.toInt()}x${r.height.toInt()}"
                    )
                }.apply { isRepeats = false; start() }
                DesktopDebugLog.info(
                    "vibrancy",
                    "NSVisualEffectView installed (sidebar-only ${rect.width.toInt()}x${rect.height.toInt()})"
                )
            }.onFailure {
                DesktopDebugLog.warn("vibrancy", "install failed: ${it.message}")
            }
        }
        if (SwingUtilities.isEventDispatchThread()) apply.run() else SwingUtilities.invokeLater(apply)
    }

    fun uninstall(window: ComposeWindow) {
        runOnAwt {
            tearDownListener(window)
            runCatching {
                val nsWindow = NsWindow.resolve(window) ?: return@runCatching
                removeOldEffectViews(nsWindow)
            }
            effectView = null
            installedFor = null
        }
    }

    private fun tearDownListener(window: ComposeWindow) {
        resizeListener?.let { window.removeComponentListener(it) }
        resizeListener = null
        // Don't null effectView here before remove — removeOldEffectViews handles views.
    }

    private fun removeOldEffectViews(nsWindow: Pointer) {
        val contentView = ObjC.msgPtr(nsWindow, ObjC.sel("contentView")) ?: return
        val subviews = ObjC.msgPtr(contentView, ObjC.sel("subviews")) ?: return
        val count = ObjC.msgLong(subviews, ObjC.sel("count"))
        val effectClass = ObjC.cls("NSVisualEffectView")
        // Remove from back to front to keep indices stable.
        for (i in (count - 1) downTo 0) {
            val child = ObjC.msgPtr(subviews, ObjC.sel("objectAtIndex:"), i) ?: continue
            val isEffect = ObjC.msgLong(child, ObjC.sel("isKindOfClass:"), effectClass)
            if (isEffect != 0L) {
                ObjC.msgVoid(child, ObjC.sel("removeFromSuperview"))
            }
        }
        effectView = null
    }

    private fun syncFrame(window: ComposeWindow) {
        val view = effectView ?: return
        runCatching {
            ObjC.msgVoid(view, ObjC.sel("setFrame:"), sidebarRect(window))
        }
    }

    private fun sidebarRect(window: ComposeWindow): NSRect {
        // AWT sizes on macOS are already in points. Do not divide by the retina
        // transform or the frost strip only covers half the rail.
        val h = (window.rootPane?.height?.takeIf { it > 0 } ?: window.height).toDouble()
        val width = WindowChrome.sidebarWidth.value.toDouble().coerceAtLeast(1.0)
        return NSRect(0.0, 0.0, width, h.coerceAtLeast(1.0))
    }

    private fun nsString(value: String): Pointer {
        val cls = ObjC.cls("NSString")
        return ObjC.msgPtr(cls, ObjC.sel("stringWithUTF8String:"), value) ?: Pointer.NULL
    }

    private fun runOnAwt(block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) block() else SwingUtilities.invokeLater(block)
    }
}

@Structure.FieldOrder("x", "y", "width", "height")
internal class NSRect(
    @JvmField var x: Double = 0.0,
    @JvmField var y: Double = 0.0,
    @JvmField var width: Double = 0.0,
    @JvmField var height: Double = 0.0,
) : Structure(), Structure.ByValue {
    constructor() : this(0.0, 0.0, 0.0, 0.0)
}

internal object ObjC {
    private val lib: NativeLibrary = NativeLibrary.getInstance("objc")
    private val msgSend: Function = lib.getFunction("objc_msgSend")

    fun cls(name: String): Pointer =
        lib.getFunction("objc_getClass").invokePointer(arrayOf(name))
            ?: Pointer.NULL

    fun sel(name: String): Pointer =
        lib.getFunction("sel_registerName").invokePointer(arrayOf(name))
            ?: Pointer.NULL

    fun msgPtr(receiver: Pointer?, selector: Pointer?, vararg args: Any?): Pointer? {
        if (receiver == null || receiver == Pointer.NULL) return null
        return msgSend.invokePointer(buildArgs(receiver, selector, args))
    }

    fun msgVoid(receiver: Pointer?, selector: Pointer?, vararg args: Any?) {
        if (receiver == null || receiver == Pointer.NULL) return
        msgSend.invokeVoid(buildArgs(receiver, selector, args))
    }

    fun msgLong(receiver: Pointer?, selector: Pointer?, vararg args: Any?): Long {
        if (receiver == null || receiver == Pointer.NULL) return 0L
        return msgSend.invokeLong(buildArgs(receiver, selector, args))
    }

    private fun buildArgs(receiver: Pointer?, selector: Pointer?, args: Array<out Any?>): Array<Any?> {
        val out = arrayOfNulls<Any?>(2 + args.size)
        out[0] = receiver
        out[1] = selector
        if (args.isNotEmpty()) {
            System.arraycopy(args, 0, out, 2, args.size)
        }
        return out
    }
}

/** Resolve the AppKit NSWindow* for a Compose window. */
internal object NsWindow {
    fun resolve(window: ComposeWindow): Pointer? {
        val handle = runCatching { window.windowHandle }.getOrDefault(0L)
        if (handle != 0L) return Pointer(handle)

        return runCatching {
            val peer = peerOf(window) ?: return null
            val platformWindow = platformWindowOf(peer) ?: return null
            val ptr = nsWindowPtrOf(platformWindow)
            if (ptr == 0L) null else Pointer(ptr)
        }.getOrNull()
    }

    private fun peerOf(component: Component): Any? {
        runCatching {
            val m = Component::class.java.getDeclaredMethod("getPeer")
            m.isAccessible = true
            return m.invoke(component)
        }
        return runCatching {
            val accessor = Class.forName("sun.awt.AWTAccessor")
            val get = accessor.getMethod("getComponentAccessor")
            val componentAccessor = get.invoke(null)
            componentAccessor.javaClass.getMethod("getPeer", Component::class.java)
                .invoke(componentAccessor, component)
        }.getOrNull()
    }

    private fun platformWindowOf(peer: Any): Any? {
        runCatching {
            val f = peer.javaClass.getDeclaredField("platformWindow")
            f.isAccessible = true
            return f.get(peer)
        }
        return runCatching {
            peer.javaClass.getMethod("getPlatformWindow").invoke(peer)
        }.getOrNull()
    }

    private fun nsWindowPtrOf(platformWindow: Any): Long {
        val methods = listOf("getNSWindowPtr", "getWindowPtr", "getNativeWindow")
        for (name in methods) {
            val value = runCatching {
                platformWindow.javaClass.getMethod(name).invoke(platformWindow)
            }.getOrNull()
            when (value) {
                is Long -> if (value != 0L) return value
                is Number -> if (value.toLong() != 0L) return value.toLong()
            }
        }
        val fields = listOf("ptr", "pointer", "nsWindowPtr")
        for (name in fields) {
            val value = runCatching {
                val f = platformWindow.javaClass.getDeclaredField(name)
                f.isAccessible = true
                f.get(platformWindow)
            }.getOrNull()
            when (value) {
                is Long -> if (value != 0L) return value
                is Pointer -> return Pointer.nativeValue(value)
                is Number -> if (value.toLong() != 0L) return value.toLong()
            }
        }
        return 0L
    }
}

@Suppress("unused")
private interface ObjcMarker : Library {
    companion object {
        val INSTANCE: ObjcMarker? = runCatching {
            Native.load("objc", ObjcMarker::class.java)
        }.getOrNull()
    }
}
