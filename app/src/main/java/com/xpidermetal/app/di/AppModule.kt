package com.xpidermetal.app.di

import android.content.Context
import androidx.room.Room
import com.xpidermetal.app.data.db.CollectionFavoritesDao
import com.xpidermetal.app.data.db.HistoryDao
import com.xpidermetal.app.data.db.JellyfinDao
import com.xpidermetal.app.data.db.PlayStatsDao
import com.xpidermetal.app.data.db.PlaylistDao
import com.xpidermetal.app.data.db.SafFolderDao
import com.xpidermetal.app.data.db.SleepDao
import com.xpidermetal.app.data.db.TrackAnalysisDao
import com.xpidermetal.app.data.db.TrackDao
import com.xpidermetal.app.data.db.XpiderDatabase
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
    @Singleton
    fun provideOkHttpClient(): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
}
