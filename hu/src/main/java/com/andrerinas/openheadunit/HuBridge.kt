package com.andrerinas.openheadunit

/** Lets Car Home show the Android Auto picture inside its own screen instead of a separate full-screen activity. */
object HuBridge {
    /** Returns true when the host took over showing the projection, so the service must not launch the activity. */
    @Volatile var embedHandler: (() -> Boolean)? = null
}
