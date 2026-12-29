package com.buka.reborn.di

import android.content.Context
import androidx.room.Room
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.buka.reborn.data.local.BukaDatabase
import com.buka.reborn.data.local.BukaDao
import com.buka.reborn.data.remote.protocol.CopyProtocol
import com.buka.reborn.data.remote.ssl.BukaSslSocketFactory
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
object BukaModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): BukaDatabase =
        Room.databaseBuilder(context, BukaDatabase::class.java, "buka_reborn.db")
            .addMigrations(BukaDatabase.MIGRATION_1_2, BukaDatabase.MIGRATION_2_3)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideDao(db: BukaDatabase): BukaDao = db.dao()

    @Provides
    @Singleton
    fun provideImageLoader(
        @ApplicationContext context: Context,
    ): ImageLoader {
        val client = BukaSslSocketFactory.newOkHttpClientBuilder()
            .addInterceptor { chain ->
                val original = chain.request()
                val host = original.url.host
                val req = when {
                    // 哔哩轻小说封面 / 正文图床：复刻 App WebView 指纹
                    host.endsWith("bilinovel.net") || host == "telegra.ph" || host.endsWith("readpai.com") ->
                        original.newBuilder()
                            .header("User-Agent", com.buka.reborn.data.remote.bili.BiliNovelClient.USER_AGENT)
                            .header("referer", com.buka.reborn.data.remote.bili.BiliNovelClient.BASE + "/")
                            .build()
                    else -> original.newBuilder()
                        .header("User-Agent", CopyProtocol.USER_AGENT)
                        .header("referer", CopyProtocol.REFERER)
                        .build()
                }
                chain.proceed(req)
            }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
        return ImageLoader.Builder(context)
            .okHttpClient(client)
            .components {
                if (android.os.Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory())
                else add(GifDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }
}
