package com.shibma.island

import android.app.Application
import com.shibma.island.data.IslandPreferences
import com.shibma.island.data.LyricsCache
import com.shibma.island.data.PerSongOffsetStore

class IslandApplication : Application() {

    lateinit var preferences: IslandPreferences
        private set

    lateinit var lyricsCache: LyricsCache
        private set

    lateinit var offsetStore: PerSongOffsetStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        preferences = IslandPreferences(this)
        lyricsCache = LyricsCache(this)
        offsetStore = PerSongOffsetStore(this)
    }

    companion object {
        @Volatile
        lateinit var instance: IslandApplication
            private set
    }
}
