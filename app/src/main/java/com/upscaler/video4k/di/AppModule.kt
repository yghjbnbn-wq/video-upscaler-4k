package com.upscaler.video4k.di

import android.content.Context
import com.upscaler.video4k.engine.FrameProcessor
import com.upscaler.video4k.engine.RealESRGANEngine
import com.upscaler.video4k.engine.VideoProcessor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideRealESRGANEngine(
        @ApplicationContext context: Context
    ): RealESRGANEngine {
        return RealESRGANEngine(context)
    }

    @Provides
    @Singleton
    fun provideFrameProcessor(
        upscalerEngine: RealESRGANEngine
    ): FrameProcessor {
        return FrameProcessor(upscalerEngine)
    }

    @Provides
    @Singleton
    fun provideVideoProcessor(
        @ApplicationContext context: Context,
        upscalerEngine: RealESRGANEngine,
        frameProcessor: FrameProcessor
    ): VideoProcessor {
        return VideoProcessor(context, upscalerEngine, frameProcessor)
    }
}
