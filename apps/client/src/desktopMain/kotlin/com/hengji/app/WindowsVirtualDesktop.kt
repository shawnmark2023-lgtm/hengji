package com.hengji.app

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.COM.Unknown
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.W32Errors
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.awt.Component

internal data class VirtualDesktopPlacementResult(
    val moved: Boolean,
    val onCurrentDesktop: Boolean,
    val targetDesktopGuid: String,
    val assignedDesktopGuid: String,
)

internal object WindowsVirtualDesktop {
    private val CLSID_VIRTUAL_DESKTOP_MANAGER = Guid.CLSID("{AA509086-5CA9-4C25-8F95-589D3C07B48A}")
    private val IID_VIRTUAL_DESKTOP_MANAGER = Guid.IID("{A5CD92FF-29BE-454C-8D04-D82879FB3F1B}")
    private const val REG_KEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\VirtualDesktops"
    private const val REG_VALUE = "VirtualDesktopIDs"

    fun requestedDesktopIndex(): Int? =
        System.getenv("HENGJI_VIRTUAL_DESKTOP")
            ?.trim()
            ?.toIntOrNull()
            ?.takeIf { it >= 1 }

    fun placeOwnedWindowOnDesktop(
        component: Component,
        windowHandle: Long,
        oneBasedIndex: Int,
    ): VirtualDesktopPlacementResult? {
        if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) return null
        if (oneBasedIndex < 1) return null
        return try {
            val hwndPointer = if (windowHandle != 0L) {
                Pointer(windowHandle)
            } else {
                Native.getComponentPointer(component)
            } ?: return null

            val bytes = Advapi32Util.registryGetBinaryValue(WinReg.HKEY_CURRENT_USER, REG_KEY, REG_VALUE)
            val totalDesktops = bytes.size / 16
            if (oneBasedIndex > totalDesktops) return null
            val targetSlice = bytes.copyOfRange((oneBasedIndex - 1) * 16, oneBasedIndex * 16)
            val targetGuid = Guid.GUID(targetSlice).toGuidString()
            val guidMem = Memory(16).apply {
                write(0, targetSlice, 0, 16)
            }

            Ole32.INSTANCE.CoInitializeEx(Pointer.NULL, Ole32.COINIT_APARTMENTTHREADED)
            val ppv = PointerByReference()
            val createHr = Ole32.INSTANCE.CoCreateInstance(
                CLSID_VIRTUAL_DESKTOP_MANAGER,
                Pointer.NULL,
                23, // CLSCTX_ALL (VirtualDesktopManager is hosted in explorer.exe)
                IID_VIRTUAL_DESKTOP_MANAGER,
                ppv,
            )
            if (W32Errors.FAILED(createHr) || ppv.value == null) return null
            val manager = VirtualDesktopManagerCom(ppv.value)
            try {
                val hwnd = HWND(hwndPointer)
                val moveHr = manager.moveWindowToDesktop(hwnd, guidMem)
                val onCurrentRef = IntByReference(1)
                val isCurrentHr = manager.isWindowOnCurrentVirtualDesktop(hwnd, onCurrentRef)
                val assignedMem = Memory(16)
                val getIdHr = manager.getWindowDesktopId(hwnd, assignedMem)
                val assignedGuid = if (getIdHr == 0) {
                    Guid.GUID(assignedMem.getByteArray(0, 16)).toGuidString()
                } else {
                    ""
                }
                val onCurrent = if (isCurrentHr == 0) onCurrentRef.value != 0 else true
                val verified = moveHr == 0 && !onCurrent && assignedGuid.equals(targetGuid, ignoreCase = true)
                VirtualDesktopPlacementResult(
                    moved = verified,
                    onCurrentDesktop = onCurrent,
                    targetDesktopGuid = targetGuid,
                    assignedDesktopGuid = assignedGuid,
                )
            } finally {
                manager.Release()
            }
        } catch (_: Exception) {
            null
        }
    }

    private class VirtualDesktopManagerCom(pvInstance: Pointer) : Unknown(pvInstance) {
        // vtable: 0=QueryInterface, 1=AddRef, 2=Release,
        // 3=IsWindowOnCurrentVirtualDesktop, 4=GetWindowDesktopId, 5=MoveWindowToDesktop
        fun isWindowOnCurrentVirtualDesktop(hwnd: HWND, onCurrentDesktop: IntByReference): Int =
            _invokeNativeInt(3, arrayOf(pointer, hwnd, onCurrentDesktop.pointer))

        fun getWindowDesktopId(hwnd: HWND, desktopIdOut: Pointer): Int =
            _invokeNativeInt(4, arrayOf(pointer, hwnd, desktopIdOut))

        fun moveWindowToDesktop(hwnd: HWND, desktopIdRefGuid: Pointer): Int =
            _invokeNativeInt(5, arrayOf(pointer, hwnd, desktopIdRefGuid))
    }
}
