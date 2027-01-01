package com.provideo.data.di

import com.provideo.data.repository.EqualizerRepositoryImpl
import com.provideo.data.repository.SettingsRepositoryImpl
import com.provideo.data.repository.StreamRepositoryImpl
import com.provideo.data.repository.SubtitleRepositoryImpl
import com.provideo.data.repository.VideoLibraryRepositoryImpl
import com.provideo.domain.repository.EqualizerRepository
import com.provideo.domain.repository.SettingsRepository
import com.provideo.domain.repository.StreamRepository
import com.provideo.domain.repository.SubtitleRepository
import com.provideo.domain.repository.VideoLibraryRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    @Singleton
    abstract fun bindVideoLibraryRepository(impl: VideoLibraryRepositoryImpl): VideoLibraryRepository

    @Binds
    @Singleton
    abstract fun bindSubtitleRepository(impl: SubtitleRepositoryImpl): SubtitleRepository

    @Binds
    @Singleton
    abstract fun bindStreamRepository(impl: StreamRepositoryImpl): StreamRepository

    @Binds
    @Singleton
    abstract fun bindEqualizerRepository(impl: EqualizerRepositoryImpl): EqualizerRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository
}
