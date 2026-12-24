package com.devbyajay.spiderbattery.state

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArraySet

/**
 * In-process observable state keeping MainActivity synchronized with OverlayForegroundService.
 */
object OverlayRuntimeState {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<(Boolean) -> Unit>()

    @Volatile
    private var serviceRunning: Boolean = false

    fun isServiceRunning(): Boolean = serviceRunning

    fun setServiceRunning(running: Boolean) {
        if (serviceRunning == running) return
        serviceRunning = running
        dispatchToListeners(running)
    }

    fun addListener(listener: (Boolean) -> Unit) {
        listeners.add(listener)
        val current = serviceRunning
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listener(current)
        } else {
            mainHandler.post { listener(current) }
        }
    }

    fun removeListener(listener: (Boolean) -> Unit) {
        listeners.remove(listener)
    }

    private fun dispatchToListeners(running: Boolean) {
        val notify = Runnable {
            for (listener in listeners) {
                listener(running)
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            notify.run()
        } else {
            mainHandler.post(notify)
        }
    }
}

