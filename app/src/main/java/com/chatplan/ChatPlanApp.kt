package com.chatplan

import android.app.Application
import android.content.Context
import com.chatplan.core.Notifier
import com.chatplan.data.AppDao
import com.chatplan.data.AppDatabase

class ChatPlanApp : Application() {
    val db by lazy { AppDatabase.build(this) }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
    }
}

val Context.dao: AppDao get() = (applicationContext as ChatPlanApp).db.dao()
