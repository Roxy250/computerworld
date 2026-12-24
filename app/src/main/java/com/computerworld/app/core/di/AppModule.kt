package com.computerworld.app.core.di

import android.content.Context
import androidx.room.Room
import com.computerworld.app.data.local.AppDatabase
import com.computerworld.app.data.local.AuditDao
import com.computerworld.app.data.local.ApplicationDao
import com.computerworld.app.data.local.BillDao
import com.computerworld.app.data.local.CustomerDao
import com.computerworld.app.data.local.LedgerDao
import com.computerworld.app.data.local.ItemDao
import com.computerworld.app.data.local.MIGRATION_1_2
import com.computerworld.app.data.local.MIGRATION_2_3
import com.computerworld.app.data.local.MIGRATION_3_4
import com.computerworld.app.data.local.MIGRATION_4_5
import com.computerworld.app.data.local.PermissionDao
import com.computerworld.app.data.local.StockDao
import com.computerworld.app.data.local.UserDao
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
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "computerworld.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .build()

    @Provides
    fun provideItemDao(db: AppDatabase): ItemDao = db.itemDao()

    @Provides
    fun provideUserDao(db: AppDatabase): UserDao = db.userDao()

    @Provides
    fun providePermissionDao(db: AppDatabase): PermissionDao = db.permissionDao()

    @Provides
    fun provideAuditDao(db: AppDatabase): AuditDao = db.auditDao()

    @Provides
    fun provideBillDao(db: AppDatabase): BillDao = db.billDao()

    @Provides
    fun provideCustomerDao(db: AppDatabase): CustomerDao = db.customerDao()

    @Provides
    fun provideLedgerDao(db: AppDatabase): LedgerDao = db.ledgerDao()

    @Provides
    fun provideApplicationDao(db: AppDatabase): ApplicationDao = db.applicationDao()

    @Provides
    fun provideStockDao(db: AppDatabase): StockDao = db.stockDao()

    @Provides
    @Singleton
    fun provideOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()
}
