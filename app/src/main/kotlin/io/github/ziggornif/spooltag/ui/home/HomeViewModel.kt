package io.github.ziggornif.spooltag.ui.home

import android.app.Application
import androidx.lifecycle.ViewModel
import io.github.ziggornif.spooltag.data.LastSpoolStore

internal class HomeViewModel(application: Application) : ViewModel() {
    val lastSpoolStore = LastSpoolStore(application)
}
