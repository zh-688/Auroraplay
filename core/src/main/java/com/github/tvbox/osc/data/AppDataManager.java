package com.github.tvbox.osc.data;

import androidx.annotation.NonNull;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.github.tvbox.osc.base.App;


/**
 * 类描述:
 *
 * @author pj567
 * @since 2020/5/15
 */
public class AppDataManager {
    private static final int DB_FILE_VERSION = 3;
    private static final String DB_NAME = "koreplay";
    private static AppDataManager manager;
    private static volatile AppDataBase dbInstance;

    private AppDataManager() {
    }

    public static void init() {
        if (manager == null) {
            synchronized (AppDataManager.class) {
                if (manager == null) {
                    manager = new AppDataManager();
                }
            }
        }
    }

    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `vodRecord` ADD COLUMN `apiUrl` TEXT");
            database.execSQL("CREATE UNIQUE INDEX `index_vodRecord_apiUrl_sourceKey_vodId` ON `vodRecord` (`apiUrl`, `sourceKey`, `vodId`)");
        }
    };

    static String dbPath() {
        return DB_NAME + ".v" + DB_FILE_VERSION + ".db";
    }

    public static AppDataBase get() {
        if (manager == null) {
            throw new RuntimeException("AppDataManager is no init");
        }
        // 双重检查：多线程首次取库只建一个实例，避免两个 Room 实例写同一文件
        AppDataBase local = dbInstance;
        if (local != null) return local;
        synchronized (AppDataManager.class) {
            if (dbInstance == null)
                dbInstance = Room.databaseBuilder(App.getInstance(), AppDataBase.class, dbPath())
                    // WAL：播放 checkpoint 写历史时不阻塞历史/收藏的读，写也少 fsync。
                    // 本地备份走事务内 JSON 导出/恢复（LocalBackupManager），不复制数据库
                    // 文件，所以 WAL 里未 checkpoint 的数据不会漏备份。
                    .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(new RoomDatabase.Callback() {
                        @Override
                        public void onCreate(@NonNull SupportSQLiteDatabase db) {
                            super.onCreate(db);
//                        LOG.i("数据库第一次创建成功");
                        }

                        @Override
                        public void onOpen(@NonNull SupportSQLiteDatabase db) {
                            super.onOpen(db);
//                        LOG.i("数据库打开成功");
                        }
                        // 暂时保留：播放器 ProgressManager 是同步接口（起播取进度、暂停存
                        // 进度都在主线程按主键查/写一行 cache），直接删掉会崩。历史/收藏/
                        // 详情的读写已在 IO 线程；等 ProgressManager 改异步预加载再移除。
                        }).allowMainThreadQueries()
                        .build();
            return dbInstance;
        }
    }
}
