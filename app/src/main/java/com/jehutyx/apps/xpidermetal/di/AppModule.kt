package com.jehutyx.apps.xpidermetal.di

import com.jehutyx.apps.xpidermetal.data.db.RadioDao
import com.jehutyx.apps.xpidermetal.data.db.PodcastDao
import com.jehutyx.apps.xpidermetal.data.db.BroadcastHistoryDao
import com.jehutyx.apps.xpidermetal.data.db.YouTubeDownloadDao
import com.jehutyx.apps.xpidermetal.data.db.GameRecordDao
import com.jehutyx.apps.xpidermetal.data.db.SongSkipDao
import android.content.Context
import androidx.room.Room
import com.jehutyx.apps.xpidermetal.data.db.CollectionFavoritesDao
import com.jehutyx.apps.xpidermetal.data.db.HistoryDao
import com.jehutyx.apps.xpidermetal.data.db.JellyfinDao
import com.jehutyx.apps.xpidermetal.data.db.PlayStatsDao
import com.jehutyx.apps.xpidermetal.data.db.PlaylistDao
import com.jehutyx.apps.xpidermetal.data.db.SafFolderDao
import com.jehutyx.apps.xpidermetal.data.db.SleepDao
import com.jehutyx.apps.xpidermetal.data.db.TrackAnalysisDao
import com.jehutyx.apps.xpidermetal.data.db.TrackDao
import com.jehutyx.apps.xpidermetal.data.db.VisDao
import com.jehutyx.apps.xpidermetal.data.db.XpiderDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): XpiderDatabase =
        Room.databaseBuilder(
            context,
            XpiderDatabase::class.java,
            "xpidermetal.db"
        ).addMigrations(*XpiderDatabase.MIGRATIONS).build()

    @Provides
    fun provideTrackDao(db: XpiderDatabase): TrackDao = db.trackDao()

    @Provides
    fun providePlaylistDao(db: XpiderDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideHistoryDao(db: XpiderDatabase): HistoryDao = db.historyDao()

    @Provides
    fun provideSafFolderDao(db: XpiderDatabase): SafFolderDao = db.safFolderDao()

    @Provides
    fun provideJellyfinDao(db: XpiderDatabase): JellyfinDao = db.jellyfinDao()

    @Provides
    fun providePlayStatsDao(db: XpiderDatabase): PlayStatsDao = db.playStatsDao()

    @Provides
    fun provideCollectionFavoritesDao(db: XpiderDatabase): CollectionFavoritesDao = db.collectionFavoritesDao()

    @Provides
    fun provideTrackAnalysisDao(db: XpiderDatabase): TrackAnalysisDao = db.trackAnalysisDao()

    @Provides
    fun provideSleepDao(db: XpiderDatabase): SleepDao = db.sleepDao()

    @Provides
    fun provideVisDao(db: XpiderDatabase): VisDao = db.visDao()

    @Provides
    fun provideYouTubeDownloadDao(db: XpiderDatabase): YouTubeDownloadDao = db.youTubeDownloadDao()

    @Provides
    fun provideSongSkipDao(db: XpiderDatabase): SongSkipDao = db.songSkipDao()

    @Provides
    fun provideGameRecordDao(db: XpiderDatabase): GameRecordDao = db.gameRecordDao()

    @Provides
    fun provideRadioDao(db: XpiderDatabase): RadioDao = db.radioDao()

    @Provides
    fun providePodcastDao(db: XpiderDatabase): PodcastDao = db.podcastDao()

    @Provides
    fun provideBroadcastHistoryDao(db: XpiderDatabase): BroadcastHistoryDao = db.broadcastHistoryDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
}
