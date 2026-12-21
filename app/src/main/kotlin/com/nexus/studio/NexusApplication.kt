package com.nexus.studio

import android.app.Application

class NexusApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
