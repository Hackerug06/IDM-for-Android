package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        DownloadTaskEntity::class,
        DownloadSegmentEntity::class,
        DownloadQueueEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class VoltDmDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun segmentDao(): SegmentDao
    abstract fun queueDao(): QueueDao

    companion object {
        @Volatile
        private var INSTANCE: VoltDmDatabase? = null

        fun getInstance(context: Context): VoltDmDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoltDmDatabase::class.java,
                    "voltdm.db"
                )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                INSTANCE?.queueDao()?.let { dao ->
                                    dao.insert(
                                        DownloadQueueEntity(
                                            id = 1L,
                                            name = "Main Download Queue",
                                            maxConcurrent = 3,
                                            isSystemQueue = true
                                        )
                                    )
                                    dao.insert(
                                        DownloadQueueEntity(
                                            id = 2L,
                                            name = "Synchronization Queue",
                                            maxConcurrent = 2,
                                            scheduleEnabled = false,
                                            startHour = 2,
                                            startMinute = 0,
                                            stopHour = 6,
                                            stopMinute = 0,
                                            wifiOnly = true,
                                            isSystemQueue = true
                                        )
                                    )
                                }
                            }
                        }
                    })
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
