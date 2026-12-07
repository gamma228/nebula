package app.nebula.vpn.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.nebula.vpn.core.connection.ConnectionManager
import app.nebula.vpn.core.connection.DefaultConnectionManager
import app.nebula.vpn.core.connection.DefaultVpnServiceController
import app.nebula.vpn.core.connection.VpnServiceController
import app.nebula.vpn.core.proxy.AndroidNetworkEnvironment
import app.nebula.vpn.core.proxy.DefaultLatencyProbe
import app.nebula.vpn.core.proxy.DefaultLatencyTester
import app.nebula.vpn.core.proxy.LatencyProbe
import app.nebula.vpn.core.proxy.LatencyTester
import app.nebula.vpn.core.proxy.LibboxCore
import app.nebula.vpn.core.proxy.NetworkEnvironment
import app.nebula.vpn.core.proxy.ProxyCore
import app.nebula.vpn.data.database.DatabaseBackupHelper
import app.nebula.vpn.data.database.NebulaDatabase
import app.nebula.vpn.data.database.dao.GroupDao
import app.nebula.vpn.data.database.dao.ProfileDao
import app.nebula.vpn.data.database.dao.RuleDao
import app.nebula.vpn.data.database.dao.SubscriptionDao
import app.nebula.vpn.data.database.dao.ThemeDao
import app.nebula.vpn.data.database.dao.TrafficStatDao
import app.nebula.vpn.data.datastore.SettingsDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profiles ADD COLUMN packetEncoding TEXT NOT NULL DEFAULT 'xudp'")
            db.execSQL("ALTER TABLE profiles ADD COLUMN headerType TEXT NOT NULL DEFAULT ''")
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE profiles ADD COLUMN wireGuardJson TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE profiles ADD COLUMN obfsPassword TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE profiles ADD COLUMN upMbps INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE profiles ADD COLUMN downMbps INTEGER NOT NULL DEFAULT 0")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): NebulaDatabase {
        DatabaseBackupHelper.backupBeforeOpenIfNeeded(
            context = context,
            dbName = "nebula.db",
            targetVersion = 3
        )
        return Room.databaseBuilder(
            context,
            NebulaDatabase::class.java,
            "nebula.db"
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()
    }

    @Provides
    fun provideProfileDao(db: NebulaDatabase): ProfileDao = db.profileDao()

    @Provides
    fun provideSubscriptionDao(db: NebulaDatabase): SubscriptionDao = db.subscriptionDao()

    @Provides
    fun provideGroupDao(db: NebulaDatabase): GroupDao = db.groupDao()

    @Provides
    fun provideRuleDao(db: NebulaDatabase): RuleDao = db.ruleDao()

    @Provides
    fun provideTrafficStatDao(db: NebulaDatabase): TrafficStatDao = db.trafficStatDao()

    @Provides
    fun provideThemeDao(db: NebulaDatabase): ThemeDao = db.themeDao()

    @Provides
    @Singleton
    fun provideSettingsDataStore(@ApplicationContext context: Context): SettingsDataStore {
        return SettingsDataStore(context)
    }

    @Provides
    @Singleton
    fun provideProxyCore(@ApplicationContext context: Context): ProxyCore {
        return LibboxCore(context)
    }

    @Provides
    @Singleton
    fun provideVpnServiceController(impl: DefaultVpnServiceController): VpnServiceController = impl

    @Provides
    @Singleton
    fun provideConnectionManager(impl: DefaultConnectionManager): ConnectionManager = impl

    @Provides
    @Singleton
    fun provideNetworkEnvironment(impl: AndroidNetworkEnvironment): NetworkEnvironment = impl

    @Provides
    @Singleton
    fun provideLatencyProbe(impl: DefaultLatencyProbe): LatencyProbe = impl

    @Provides
    @Singleton
    fun provideLatencyTester(impl: DefaultLatencyTester): LatencyTester = impl
}
