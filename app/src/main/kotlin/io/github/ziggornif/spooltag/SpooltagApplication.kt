package io.github.ziggornif.spooltag

import android.app.Application
import io.github.ziggornif.spooltag.data.DatabaseHolder
import io.github.ziggornif.spooltag.data.SyncWorker

class SpooltagApplication : Application() {
    val databaseHolder by lazy { DatabaseHolder(this) }

    override fun onCreate() {
        super.onCreate()
        SyncWorker.enqueue(this)
    }
}
