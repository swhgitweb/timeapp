package com.focus.mobile

import android.app.Application
import com.focus.mobile.data.Api

class FocusApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Api.init(this)
    }
}
