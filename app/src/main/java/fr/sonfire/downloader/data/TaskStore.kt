package fr.sonfire.downloader.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import fr.sonfire.downloader.domain.DownloadTask
import fr.sonfire.downloader.domain.TaskState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class TaskStore(context: Context, databaseName: String = "sonfire.db") : SQLiteOpenHelper(context, databaseName, null, 11) {
    private val mutableTasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = mutableTasks

    init { refresh() }

    private fun createTable(db: SQLiteDatabase, name: String) {
        db.execSQL("""CREATE TABLE $name(id TEXT PRIMARY KEY,url TEXT NOT NULL,title TEXT NOT NULL,mime TEXT,state TEXT NOT NULL,progress INTEGER,bytes INTEGER NOT NULL,total INTEGER,path TEXT,content_uri TEXT,error TEXT,created INTEGER NOT NULL,format_selector TEXT,syndication INTEGER NOT NULL DEFAULT 0,archive_plan TEXT,status_detail TEXT,archive_failures INTEGER NOT NULL DEFAULT 0,playlist_index INTEGER,speed INTEGER,eta INTEGER,convert_to_gif INTEGER NOT NULL DEFAULT 0,gif_width INTEGER NOT NULL DEFAULT 640,gif_fps INTEGER NOT NULL DEFAULT 15,export_folder TEXT,export_base TEXT,queue_position INTEGER NOT NULL DEFAULT 0,transfer_stage TEXT,retry_of TEXT,gallery_group TEXT,gallery_index INTEGER NOT NULL DEFAULT 0)""")
    }
    override fun onCreate(db: SQLiteDatabase) { createTable(db, "tasks") }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE tasks ADD COLUMN content_uri TEXT")
        if (oldVersion < 3) db.execSQL("ALTER TABLE tasks ADD COLUMN format_selector TEXT")
        if (oldVersion < 4) db.execSQL("ALTER TABLE tasks ADD COLUMN syndication INTEGER NOT NULL DEFAULT 0")
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN archive_plan TEXT")
            db.execSQL("ALTER TABLE tasks ADD COLUMN status_detail TEXT")
            db.execSQL("ALTER TABLE tasks ADD COLUMN archive_failures INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 6) db.execSQL("ALTER TABLE tasks ADD COLUMN playlist_index INTEGER")
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN speed INTEGER")
            db.execSQL("ALTER TABLE tasks ADD COLUMN eta INTEGER")
        }
        if (oldVersion < 8) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN convert_to_gif INTEGER NOT NULL DEFAULT 0")
            createTable(db, "tasks_new")
            val columns = "id,url,title,mime,state,progress,bytes,total,path,content_uri,error,created,format_selector,syndication,archive_plan,status_detail,archive_failures,playlist_index,speed,eta,convert_to_gif"
            db.execSQL("INSERT INTO tasks_new ($columns) SELECT $columns FROM tasks")
            db.execSQL("DROP TABLE tasks")
            db.execSQL("ALTER TABLE tasks_new RENAME TO tasks")
            db.execSQL("UPDATE tasks SET status_detail=NULL WHERE status_detail LIKE '%SHA-256%'")
        }
        if (oldVersion == 8) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN gif_width INTEGER NOT NULL DEFAULT 640")
            db.execSQL("ALTER TABLE tasks ADD COLUMN gif_fps INTEGER NOT NULL DEFAULT 15")
            db.execSQL("ALTER TABLE tasks ADD COLUMN export_folder TEXT")
            db.execSQL("ALTER TABLE tasks ADD COLUMN export_base TEXT")
        }
        if (oldVersion in 8..9) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN queue_position INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE tasks ADD COLUMN transfer_stage TEXT")
            db.execSQL("ALTER TABLE tasks ADD COLUMN retry_of TEXT")
            db.execSQL("UPDATE tasks SET queue_position=created")
        }
        if (oldVersion in 8..10) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN gallery_group TEXT")
            db.execSQL("ALTER TABLE tasks ADD COLUMN gallery_index INTEGER NOT NULL DEFAULT 0")
        }
    }

    @Synchronized fun upsert(task: DownloadTask) {
        val v = ContentValues().apply {
            put("id", task.id); put("url", task.url); put("title", task.title); put("mime", task.mimeType)
            put("state", task.state.name); task.progress?.let { put("progress", it) } ?: putNull("progress")
            put("bytes", task.bytesDownloaded); task.totalBytes?.let { put("total", it) } ?: putNull("total")
            put("path", task.localPath); put("content_uri", task.contentUri); put("error", task.error); put("created", task.createdAt)
            put("format_selector", task.formatSelector)
            put("syndication", if (task.syndication) 1 else 0)
            put("archive_plan", task.archivePlan)
            put("status_detail", task.statusDetail)
            put("archive_failures", task.archiveFailures)
            task.playlistIndex?.let { put("playlist_index", it) } ?: putNull("playlist_index")
            put("convert_to_gif", if (task.convertToGif) 1 else 0)
            put("gif_width", task.gifWidth); put("gif_fps", task.gifFps)
            put("export_folder", task.exportFolder); put("export_base", task.exportBaseName)
            put("queue_position", task.queuePosition); put("transfer_stage", task.stage?.name); put("retry_of", task.retryOf)
            put("gallery_group", task.galleryGroup); put("gallery_index", task.galleryIndex)
            task.speedBytesPerSecond?.let { put("speed", it) } ?: putNull("speed")
            task.etaSeconds?.let { put("eta", it) } ?: putNull("eta")
        }
        check(writableDatabase.insertWithOnConflict("tasks", null, v, SQLiteDatabase.CONFLICT_REPLACE) != -1L) { "Impossible de conserver la tâche" }
        refresh()
    }

    @Synchronized fun enqueue(task: DownloadTask) {
        val last = fr.sonfire.downloader.domain.QueueOrder.pending(tasks.value).maxOfOrNull { it.queuePosition } ?: task.createdAt
        upsert(task.copy(queuePosition = maxOf(last + 1, task.createdAt)))
    }

    @Synchronized fun movePending(id: String, direction: Int) {
        val ordered = fr.sonfire.downloader.domain.QueueOrder.move(tasks.value, id, direction)
        writableDatabase.beginTransaction()
        try {
            ordered.forEachIndexed { index, task -> writableDatabase.execSQL("UPDATE tasks SET queue_position=? WHERE id=?", arrayOf(index.toLong(), task.id)) }
            writableDatabase.setTransactionSuccessful()
        } finally { writableDatabase.endTransaction() }
        refresh()
    }

    @Synchronized fun cancelPending() {
        writableDatabase.execSQL("UPDATE tasks SET state='CANCELLED', error=NULL, transfer_stage=NULL WHERE state IN ('READY','WAITING')")
        refresh()
    }

    @Synchronized fun get(id: String): DownloadTask? = read("id=?", arrayOf(id)).firstOrNull()

    @Synchronized fun interrupt(id: String, state: TaskState, error: String? = null) {
        val current = get(id) ?: return
        val stopped = fr.sonfire.downloader.domain.TaskInterruption.apply(current, state, error)
        if (stopped != current) upsert(stopped)
    }

    @Synchronized fun clearHistory() {
        writableDatabase.delete("tasks", "state IN (?,?,?)", arrayOf(
            TaskState.COMPLETED.name, TaskState.FAILED.name, TaskState.CANCELLED.name,
        ))
        refresh()
    }

    @Synchronized fun removeHistoryEntry(id: String) {
        writableDatabase.delete("tasks", "id=? AND state IN (?,?,?)", arrayOf(id,
            TaskState.COMPLETED.name, TaskState.FAILED.name, TaskState.CANCELLED.name))
        refresh()
    }

    @Synchronized fun claimExportRecovery(id: String): DownloadTask? {
        val task = get(id) ?: return null
        if (task.state != TaskState.FAILED || task.localPath == null) return null
        val claimed = task.copy(state = TaskState.PROCESSING)
        upsert(claimed)
        return claimed
    }

    @Synchronized fun reconcileInterrupted() {
        writableDatabase.execSQL(
            "UPDATE tasks SET state='FAILED', error=? WHERE state IN ('ANALYZING','DOWNLOADING','PROCESSING')",
            arrayOf("Téléchargement interrompu. Relancez-le explicitement."),
        )
        refresh()
    }

    private fun refresh() { mutableTasks.value = read(null, null) }
    private fun read(selection: String?, args: Array<String>?): List<DownloadTask> {
        val result = mutableListOf<DownloadTask>()
        readableDatabase.query("tasks", null, selection, args, null, null, "created DESC").use { c ->
            while (c.moveToNext()) result += DownloadTask(
                id = c.getString(c.getColumnIndexOrThrow("id")), url = c.getString(c.getColumnIndexOrThrow("url")),
                title = c.getString(c.getColumnIndexOrThrow("title")), mimeType = c.stringOrNull("mime"),
                state = TaskState.valueOf(c.getString(c.getColumnIndexOrThrow("state"))),
                progress = c.intOrNull("progress"), bytesDownloaded = c.getLong(c.getColumnIndexOrThrow("bytes")),
                totalBytes = c.longOrNull("total"), localPath = c.stringOrNull("path"), contentUri = c.stringOrNull("content_uri"), error = c.stringOrNull("error"),
                formatSelector = c.stringOrNull("format_selector"),
                syndication = c.intOrNull("syndication") == 1,
                archivePlan = c.stringOrNull("archive_plan"), statusDetail = c.stringOrNull("status_detail"),
                archiveFailures = c.intOrNull("archive_failures") ?: 0,
                playlistIndex = c.intOrNull("playlist_index"), convertToGif = c.intOrNull("convert_to_gif") == 1,
                speedBytesPerSecond = c.longOrNull("speed"), etaSeconds = c.longOrNull("eta"),
                gifWidth = c.intOrNull("gif_width") ?: 640, gifFps = c.intOrNull("gif_fps") ?: 15,
                exportFolder = c.stringOrNull("export_folder"), exportBaseName = c.stringOrNull("export_base"),
                createdAt = c.getLong(c.getColumnIndexOrThrow("created")),
                galleryGroup = c.stringOrNull("gallery_group"), galleryIndex = c.intOrNull("gallery_index") ?: 0,
                queuePosition = c.getLong(c.getColumnIndexOrThrow("queue_position")), retryOf = c.stringOrNull("retry_of"),
                stage = c.stringOrNull("transfer_stage")?.let { runCatching { fr.sonfire.downloader.domain.TransferStage.valueOf(it) }.getOrNull() },
            )
        }
        return result
    }
    private fun android.database.Cursor.stringOrNull(name: String) = getColumnIndexOrThrow(name).let { if (isNull(it)) null else getString(it) }
    private fun android.database.Cursor.intOrNull(name: String) = getColumnIndexOrThrow(name).let { if (isNull(it)) null else getInt(it) }
    private fun android.database.Cursor.longOrNull(name: String) = getColumnIndexOrThrow(name).let { if (isNull(it)) null else getLong(it) }
}
