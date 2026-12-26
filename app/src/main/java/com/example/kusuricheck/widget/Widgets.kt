package com.example.kusuricheck.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

/** アプリのウィジェットをまとめて描き直す */
object Widgets {
    suspend fun updateAll(context: Context) {
        KusuriWidget().updateAll(context)
        CalendarWidget().updateAll(context)
    }
}
