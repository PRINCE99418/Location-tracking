package net.tracenet.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        LookupEntity::class,
        NumberCacheEntity::class,
        WaProfileEntity::class,
        FootprintEntity::class,
        TraceLinkEntity::class,
        TraceResultEntity::class,
        IpIntelEntity::class,
        CnicEntity::class,
        LogEntity::class,
        SettingsEntity::class,
        RegistryOverrideEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class TraceNetDatabase : RoomDatabase() {
    abstract fun lookupDao(): LookupDao
    abstract fun numberCacheDao(): NumberCacheDao
    abstract fun waProfileDao(): WaProfileDao
    abstract fun footprintDao(): FootprintDao
    abstract fun traceDao(): TraceDao
    abstract fun ipIntelDao(): IpIntelDao
    abstract fun cnicDao(): CnicDao
    abstract fun logDao(): LogDao
    abstract fun settingsDao(): SettingsDao
    abstract fun registryOverrideDao(): RegistryOverrideDao
}
