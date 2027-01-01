package com.andrerinas.openheadunit

/** Lets Car Home show the Android Auto picture inside its own screen instead of a separate full-screen activity. */
object HuBridge {
    /** Returns true when the host took over showing the projection, so the service must not launch the activity. */
    @Volatile var embedHandler: (() -> Boolean)? = null

    /** When true, covering the projection (Car Home, a map, screen dim) does not give up video focus, so a video playing inside Android Auto keeps playing. */
    @Volatile var keepVideo: Boolean = false
}
