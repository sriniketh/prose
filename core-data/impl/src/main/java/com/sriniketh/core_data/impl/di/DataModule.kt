package com.sriniketh.core_data.impl.di

import com.sriniketh.core_data.BooksRepository
import com.sriniketh.core_data.HighlightsRepository
import com.sriniketh.core_data.impl.BooksRepositoryImpl
import com.sriniketh.core_data.impl.HighlightsRepositoryImpl
import com.sriniketh.core_platform.dagger.IoDispatcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    fun providesBooksRepository(
        booksRepositoryImpl: BooksRepositoryImpl
    ): BooksRepository = booksRepositoryImpl

    @Provides
    fun providesHighlightsRepository(
        highlightsRepositoryImpl: HighlightsRepositoryImpl
    ): HighlightsRepository = highlightsRepositoryImpl

    @Provides
    @Singleton
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}
