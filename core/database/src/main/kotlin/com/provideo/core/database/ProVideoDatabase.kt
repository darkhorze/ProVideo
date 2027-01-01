package com.provideo.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.provideo.core.database.dao.CustomEqPresetDao
import com.provideo.core.database.dao.FolderMetaDao
import com.provideo.core.database.dao.NetworkStreamDao
import com.provideo.core.database.dao.PlaybackHistoryDao
import com.provideo.core.database.dao.SkipPointDao
import com.provideo.core.database.dao.SubtitleDao
import com.provideo.core.database.dao.VideoDao
import com.provideo.core.database.entity.CustomEqPresetEntity
import com.provideo.core.database.entity.FolderMetaEntity
import com.provideo.core.database.entity.NetworkStreamEntity
import com.provideo.core.database.entity.PlaybackHistoryEntity
import com.provideo.core.database.entity.SkipPointEntity
import com.provideo.core.database.entity.SubtitleEntity
import com.provideo.core.database.entity.VideoEntity
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        VideoEntity::class,
        PlaybackHistoryEntity::class,
        SubtitleEntity::class,
        FolderMetaEntity::class,
        SkipPointEntity::class,
        NetworkStreamEntity::class,
        CustomEqPresetEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class ProVideoDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao
    abstract fun playbackHistoryDao(): PlaybackHistoryDao
    abstract fun subtitleDao(): SubtitleDao
    abstract fun folderMetaDao(): FolderMetaDao
    abstract fun skipPointDao(): SkipPointDao
    abstract fun networkStreamDao(): NetworkStreamDao
    abstract fun customEqPresetDao(): CustomEqPresetDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ProVideoDatabase {
        return Room.databaseBuilder(
            context,
            ProVideoDatabase::class.java,
            "provideo.db"
        ).fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true).build()
    }

    @Provides fun provideVideoDao(db: ProVideoDatabase): VideoDao = db.videoDao()
    @Provides fun provideHistoryDao(db: ProVideoDatabase): PlaybackHistoryDao = db.playbackHistoryDao()
    @Provides fun provideSubtitleDao(db: ProVideoDatabase): SubtitleDao = db.subtitleDao()
    @Provides fun provideFolderMetaDao(db: ProVideoDatabase): FolderMetaDao = db.folderMetaDao()
    @Provides fun provideSkipPointDao(db: ProVideoDatabase): SkipPointDao = db.skipPointDao()
    @Provides fun provideNetworkStreamDao(db: ProVideoDatabase): NetworkStreamDao = db.networkStreamDao()
    @Provides fun provideCustomEqPresetDao(db: ProVideoDatabase): CustomEqPresetDao = db.customEqPresetDao()
}
