package com.chatplan.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import com.chatplan.QuickAnalyzeActivity

/** 빠른 설정의 [📅 일정 만들기] 타일: 복사한 메시지를 분석하는 창을 연다. */
class QuickTileService : TileService() {
    override fun onClick() {
        val intent = Intent(this, QuickAnalyzeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
