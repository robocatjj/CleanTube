package com.cleantube.app

import android.app.Application
import com.liskovsoft.sharedutils.prefs.GlobalPreferences
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager

class CleanTubeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        GlobalPreferences.instance(this)
        YouTubeServiceManager.instance().signInService
    }
}
