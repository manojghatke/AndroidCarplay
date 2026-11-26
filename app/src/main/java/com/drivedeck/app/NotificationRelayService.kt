package com.drivedeck.app

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.app.RemoteInput
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.ConcurrentHashMap

class NotificationRelayService : NotificationListenerService() {
    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        replyActions.remove(sbn.key)
        super.onNotificationRemoved(sbn)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val isCall = sbn.notification.category == Notification.CATEGORY_CALL
        if (sbn.packageName == packageName || (sbn.isOngoing && !isCall) ||
            sbn.notification.flags and 0x200 != 0) return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString()
            ?: extras.getCharSequence("android.bigText")?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        val replyAction = sbn.notification.actions?.firstOrNull { !it.remoteInputs.isNullOrEmpty() }
        if (replyAction != null) replyActions[sbn.key] = replyAction else replyActions.remove(sbn.key)
        val eventKey = if (replyAction != null) "reply:" + sbn.key else sbn.key
        val app = if (isCall) "incoming-call:" + sbn.packageName else sbn.packageName
        LinkManager.sendNotification(app, title, text, eventKey)
    }

    companion object {
        private val replyActions = ConcurrentHashMap<String, Notification.Action>()

        @JvmStatic
        fun sendReply(context: Context, notificationKey: String, replyText: String): Boolean {
            val action = replyActions[notificationKey] ?: return false
            val inputs = action.remoteInputs ?: return false
            return try {
                val fillInIntent = Intent()
                val results = Bundle()
                inputs.forEach { results.putCharSequence(it.resultKey, replyText) }
                RemoteInput.addResultsToIntent(inputs, fillInIntent, results)
                action.actionIntent.send(context, 0, fillInIntent)
                true
            } catch (_: Exception) {
                false
            }
        }

        /**
         * Uses sessions exposed by apps that allow notification-listener media control.
         * No audio is routed by DriveDeck; the source music app remains the media player.
         */
        @JvmStatic
        fun controlMedia(context: Context, command: String) {
            try {
                val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                val sessions = manager.getActiveSessions(
                    ComponentName(context, NotificationRelayService::class.java)
                )
                val controller = sessions.firstOrNull {
                    it.playbackState?.state == PlaybackState.STATE_PLAYING
                } ?: sessions.firstOrNull() ?: return
                when (command) {
                    "PLAY_PAUSE" -> {
                        if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) {
                            controller.transportControls.pause()
                        } else {
                            controller.transportControls.play()
                        }
                    }
                    "NEXT" -> controller.transportControls.skipToNext()
                    "PREVIOUS" -> controller.transportControls.skipToPrevious()
                }
            } catch (_: SecurityException) {
                // Notification-listener access has not been granted on this phone.
            } catch (_: Exception) {
                // Some media apps do not expose transport controls.
            }
        }
    }
}
