package com.github.tvbox.osc.data

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.github.tvbox.osc.cache.PlayProgress
import com.github.tvbox.osc.cache.VodCollect
import com.github.tvbox.osc.cache.VodRecord
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * schema v3 重置策略：旧版（v2，cache blob + dataJson 历史 + 无 apiUrl 收藏）
 * 数据库文件用线上 builder 打开时整库 destructive 重建，不崩、不半迁移，
 * 历史/收藏/进度清空后新表可正常读写。老数据不保是已确认的取舍。
 */
class HistoryMigrationTest {
    @Test fun oldSchemaDatabaseIsResetToV3WithoutCrashing() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "history-migration-${UUID.randomUUID()}.db"
        val old = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE `cache` (`key` TEXT NOT NULL, `data` BLOB, PRIMARY KEY(`key`))")
                db.execSQL("CREATE TABLE `vodCollect` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vodId` TEXT, `updateTime` INTEGER NOT NULL, `sourceKey` TEXT, `name` TEXT, `pic` TEXT)")
                db.execSQL("CREATE TABLE `vodRecord` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vodId` TEXT, `updateTime` INTEGER NOT NULL, `sourceKey` TEXT, `dataJson` TEXT, `apiUrl` TEXT)")
                db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
                db.execSQL("INSERT INTO room_master_table VALUES (42,'ba4eefe4bec99210a4f9ed7c2bbec73e')")
                db.execSQL("INSERT INTO vodRecord(vodId,updateTime,sourceKey,dataJson,apiUrl) VALUES('legacy',10,'same-site','{}','https://example.test/a')")
                db.execSQL("INSERT INTO vodCollect(vodId,updateTime,sourceKey,name,pic) VALUES('legacy',10,'same-site','旧收藏','')")
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = error("Unexpected upgrade")
        }
        try {
            val config = SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(old).build()
            FrameworkSQLiteOpenHelperFactory().create(config).use { it.writableDatabase }
            val db = AppDataManager.builder(context, name).allowMainThreadQueries().build()
            try {
                // 旧数据整库清空，cache 表不存在
                assertEquals(0, db.vodRecordDao.getCount("https://example.test/a"))
                assertTrue(db.vodCollectDao.getAll("https://example.test/a").isEmpty())
                db.openHelper.readableDatabase.query(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name='cache'",
                ).use { assertTrue(!it.moveToFirst()) }
                assertEquals(3, db.openHelper.readableDatabase.version)
                // 新表可写可读：同 sourceKey+vodId 在两个接口互不串台
                for (api in listOf("https://example.test/a", "https://example.test/b")) {
                    db.vodRecordDao.insert(VodRecord().apply {
                        apiUrl = api; sourceKey = "same-site"; vodId = "same-id"
                        updateTime = 20; name = "片名"; playPosition = 10_000
                    })
                    db.vodCollectDao.insert(VodCollect().apply {
                        apiUrl = api; sourceKey = "same-site"; vodId = "same-id"
                        updateTime = 20; name = "片名"
                    })
                }
                db.playProgressDao.save(PlayProgress().apply {
                    key = "vod-progress:test"; positionMs = 42_000; updateTime = 20
                })
                assertEquals(1, db.vodRecordDao.getCount("https://example.test/a"))
                assertEquals(1, db.vodCollectDao.getAll("https://example.test/b").size)
                assertEquals(42_000L, db.playProgressDao.get("vod-progress:test").positionMs)
            } finally {
                db.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
