package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        VaultProfileEntity::class,
        SavedAddressEntity::class,
        NonceAccountEntity::class,
        PaymentEntity::class,
        UsedCodeEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SolPayDatabase : RoomDatabase() {
    abstract fun solPayDao(): SolPayDao

    companion object {
        @Volatile
        private var INSTANCE: SolPayDatabase? = null

        fun getInstance(context: Context): SolPayDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SolPayDatabase::class.java,
                    "sol_pay_vault.db"
                ).build().also { INSTANCE = it }
            }
    }
}
