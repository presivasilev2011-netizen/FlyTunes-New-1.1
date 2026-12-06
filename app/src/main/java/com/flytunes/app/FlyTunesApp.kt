package com.flytunes.app

import android.app.Application
import com.flytunes.app.player.PlayerController

class FlyTunesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PlayerController.init(this)
    }
}
