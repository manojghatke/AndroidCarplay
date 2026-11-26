package com.drivedeck.app

import android.telecom.Call
import android.telecom.InCallService
import android.telecom.VideoProfile

/**
 * Optional call-control bridge. Android invokes this service only when DriveDeck
 * has been selected as the phone's default dialer.
 */
class DriveDeckInCallService : InCallService() {
    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        activeCall = call
        call.registerCallback(callback)
        publish(call)
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(callback)
        if (activeCall === call) activeCall = null
        LinkManager.sendNotification("call-control", "Call", "IDLE", "call")
        super.onCallRemoved(call)
    }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            publish(call)
        }
        override fun onDetailsChanged(call: Call, details: Call.Details) {
            publish(call)
        }
    }

    private fun publish(call: Call) {
        val number = call.details.handle?.schemeSpecificPart?.takeIf { it.isNotBlank() } ?: "Unknown caller"
        val state = when (call.state) {
            Call.STATE_RINGING -> "RINGING"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "DIALING"
            Call.STATE_ACTIVE -> "ACTIVE"
            Call.STATE_HOLDING -> "HOLDING"
            Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> "ENDING"
            else -> "CALL"
        }
        LinkManager.sendNotification("call-control", number, state, "call")
    }

    companion object {
        @Volatile private var activeCall: Call? = null

        @JvmStatic
        fun handleRemoteCommand(command: String): Boolean {
            val call = activeCall ?: return false
            return try {
                when (command) {
                    "ANSWER" -> if (call.state == Call.STATE_RINGING) {
                        call.answer(VideoProfile.STATE_AUDIO_ONLY)
                    } else return false
                    "REJECT" -> if (call.state == Call.STATE_RINGING) {
                        call.reject(false, null)
                    } else return false
                    "END" -> if (call.state == Call.STATE_ACTIVE || call.state == Call.STATE_HOLDING) {
                        call.disconnect()
                    } else return false
                    else -> return false
                }
                true
            } catch (_: Exception) { false }
        }
    }
}
