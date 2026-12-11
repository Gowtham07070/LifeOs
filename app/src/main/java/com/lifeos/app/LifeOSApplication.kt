package com.lifeos.app
import android.app.Application
import androidx.room.Room
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
class LifeOSApplication : Application() {
    val database: LifeDatabase by lazy {
        System.loadLibrary("sqlcipher")
        Room.databaseBuilder(this, LifeDatabase::class.java, "lifeos.db")
            .openHelperFactory(SupportOpenHelperFactory(LocalKey.load(this))).addMigrations(MIGRATION_1_2,MIGRATION_2_3,MIGRATION_3_4,MIGRATION_4_5,MIGRATION_5_6,MIGRATION_6_7,MIGRATION_7_8,MIGRATION_8_9).build().also { it.openHelper.writableDatabase }
    }
    val repository by lazy { LifeRepository(database) }
}
