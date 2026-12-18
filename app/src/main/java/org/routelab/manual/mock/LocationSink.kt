package org.routelab.manual.mock

import org.routelab.manual.walk.WalkSample

interface LocationSink {
    /** May throw [SecurityException] when the app is not the selected mock location app. */
    fun start()

    fun push(sample: WalkSample)

    fun stop()
}
