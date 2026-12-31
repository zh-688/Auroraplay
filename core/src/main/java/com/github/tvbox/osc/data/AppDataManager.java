package com.github.tvbox.osc.data;

import android.content.Context;

import androidx.room.Room;
import androidx.room.RoomDatabase;

import com.github.tvbox.osc.base.App;

/**
 * 本地库单例。文件名与 schema 版本统一：文件名固定 {@code shiguang.db}，
 * 版本只认 {@link AppDataBase} 的 @Database version（当前 3），不再有
 * 旧版"文件名 v3 / schema v2"两个版本号对不上的情况。
 *
 * <p><b>重置策略（明示）</b>：不写迁移，升/降级一律 destructive fallback
 * 整库重建——历史、收藏、播放进度会清空（Aurora 已确认老数据不保，
 * 2026-12-31）。以后 schema 再变同样整库重置，除非届时明确要保数据
 * 再补 Migration 并撤掉 fallback。旧文件 koreplay.v3.db 首次打开新库前
 * 顺手删掉，不留孤儿占空间。
 */
public class AppDataManager {
    private static final String DB_NAME = "shiguang.db";
    /** schema v3 之前的旧库文件名（整库重置后删除）。 */
    private static final String[] LEGACY_DB_NAMES = {"koreplay.v3.db", "koreplay.db"};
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

    /** 统一的建库配置（测试也走这里，保证测的就是线上策略）。 */
    static RoomDatabase.Builder<AppDataBase> builder(Context context, String name) {
        return Room.databaseBuilder(context, AppDataBase.class, name)
                // WAL：播放 checkpoint 写历史时不阻塞历史/收藏的读，写也少 fsync。
                // 本地备份走事务内 JSON 导出/恢复（LocalBackupManager），不复制数据库
                // 文件，所以 WAL 里未 checkpoint 的数据不会漏备份。
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                // 明示重置：无迁移路径时整库重建（历史/收藏/进度清空），不崩、不半迁移。
                .fallbackToDestructiveMigration()
                .fallbackToDestructiveMigrationOnDowngrade();
        // 不放行主线程查询：播放进度走 ProgressStore 内存+异步写，
        // 历史/收藏/详情/备份的同步 DAO 都在 IO 线程，观察流由 Room
        // 自己的查询线程执行。
    }

    public static AppDataBase get() {
        if (manager == null) {
            throw new RuntimeException("AppDataManager is no init");
        }
        // 双重检查：多线程首次取库只建一个实例，避免两个 Room 实例写同一文件
        AppDataBase local = dbInstance;
        if (local != null) return local;
        synchronized (AppDataManager.class) {
            if (dbInstance == null) {
                Context context = App.getInstance();
                if (!context.getDatabasePath(DB_NAME).exists()) {
                    for (String legacy : LEGACY_DB_NAMES) context.deleteDatabase(legacy);
                }
                dbInstance = builder(context, DB_NAME).build();
            }
            return dbInstance;
        }
    }
}
