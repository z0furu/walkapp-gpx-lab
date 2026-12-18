package com.walkapp.mock

import com.walkapp.walk.WalkSample

interface LocationSink {
    /** May throw [SecurityException] when the app is not the selected mock location app. */
    fun start()

    fun push(sample: WalkSample)

    fun stop()
}
