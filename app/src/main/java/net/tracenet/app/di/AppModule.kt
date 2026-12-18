package net.tracenet.app.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.tracenet.app.data.datastore.EncryptedSessionStore
import net.tracenet.app.data.db.CnicDao
import net.tracenet.app.data.db.FootprintDao
import net.tracenet.app.data.db.IpIntelDao
import net.tracenet.app.data.db.LogDao
import net.tracenet.app.data.db.LookupDao
import net.tracenet.app.data.db.NumberCacheDao
import net.tracenet.app.data.db.RegistryOverrideDao
import net.tracenet.app.data.db.SettingsDao
import net.tracenet.app.data.db.TraceDao
import net.tracenet.app.data.db.TraceNetDatabase
import net.tracenet.app.data.db.WaProfileDao
import net.tracenet.app.network.TraceHttpApi
import net.tracenet.app.network.TraceNetworkFactory
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = TraceNetworkFactory.createOkHttpClient()

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit =
        TraceNetworkFactory.createRetrofit(okHttpClient)

    @Provides
    @Singleton
    fun provideTraceHttpApi(retrofit: Retrofit): TraceHttpApi =
        retrofit.create(TraceHttpApi::class.java)

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        sessionStore: EncryptedSessionStore
    ): TraceNetDatabase {
        val builder = Room.databaseBuilder(
            context,
            TraceNetDatabase::class.java,
            "tracenet_encrypted.db"
        )
        runCatching {
            System.loadLibrary("sqlcipher")
            val passphrase = sessionStore.getOrCreateDbPassphrase()
            builder.openHelperFactory(SupportOpenHelperFactory(passphrase))
        }
        return builder.fallbackToDestructiveMigration(true).build()
    }

    @Provides fun provideLookupDao(db: TraceNetDatabase): LookupDao = db.lookupDao()
    @Provides fun provideNumberCacheDao(db: TraceNetDatabase): NumberCacheDao = db.numberCacheDao()
    @Provides fun provideWaProfileDao(db: TraceNetDatabase): WaProfileDao = db.waProfileDao()
    @Provides fun provideFootprintDao(db: TraceNetDatabase): FootprintDao = db.footprintDao()
    @Provides fun provideTraceDao(db: TraceNetDatabase): TraceDao = db.traceDao()
    @Provides fun provideIpIntelDao(db: TraceNetDatabase): IpIntelDao = db.ipIntelDao()
    @Provides fun provideCnicDao(db: TraceNetDatabase): CnicDao = db.cnicDao()
    @Provides fun provideLogDao(db: TraceNetDatabase): LogDao = db.logDao()
    @Provides fun provideSettingsDao(db: TraceNetDatabase): SettingsDao = db.settingsDao()
    @Provides fun provideRegistryOverrideDao(db: TraceNetDatabase): RegistryOverrideDao = db.registryOverrideDao()
}
