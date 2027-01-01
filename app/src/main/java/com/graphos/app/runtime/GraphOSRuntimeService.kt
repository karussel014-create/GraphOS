package com.graphos.app.runtime

import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.graphos.app.GraphOSApp
import com.graphos.app.R

class GraphOSRuntimeService : Service() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, GraphOSApp.RUNTIME_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("GraphOS runtime")
            .setContentText("Running a user-requested task")
            .setOngoing(true)
            .build()
        startForeground(1001, notification)
        return START_NOT_STICKY
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
