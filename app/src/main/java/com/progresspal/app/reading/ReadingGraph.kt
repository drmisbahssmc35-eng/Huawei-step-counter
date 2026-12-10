package com.progresspal.app.reading

import android.content.Context
import android.net.Uri
import com.progresspal.app.reading.data.AppDatabase
import com.progresspal.app.reading.data.BookRepository
import com.progresspal.app.reading.data.Settings
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.flow.MutableStateFlow

/** Reading Tracker (PDF books) inside Progress Pal: its database, settings and incoming PDFs. */
/** One tracker (its own books, database, goal and Simple Time Tracker choices). */
class ReadingSpace(
    val key: String,
    val title: String,
    val repository: BookRepository,
    val settings: Settings,
)

object ReadingGraph {
    lateinit var reading: ReadingSpace
        private set
    lateinit var hadith: ReadingSpace
        private set
    lateinit var islamic: ReadingSpace
        private set
    /** All trackers, in menu order. */
    val all: List<ReadingSpace> get() = listOf(reading, hadith, islamic)
    val repository: BookRepository get() = reading.repository
    val settings: Settings get() = reading.settings

    /** A PDF shared / "opened with" Progress Pal, waiting to be added to the library. */
    val incoming = MutableStateFlow<Uri?>(null)

    fun init(context: Context) {
        if (::reading.isInitialized) return
        val app = context.applicationContext
        PDFBoxResourceLoader.init(app)
        reading = ReadingSpace("reading", "Reading Tracker", BookRepository(app, AppDatabase.build(app).bookDao()), Settings(app))
        hadith = ReadingSpace(
            "hadith", "Hadith Reading Tracker",
            BookRepository(app, AppDatabase.build(app, "hadith_tracker.db").bookDao(), "hadith_"),
            Settings(app, "hadith_settings"),
        )
        islamic = ReadingSpace(
            "islamic", "Islamic Book Reading Tracker",
            BookRepository(app, AppDatabase.build(app, "islamic_tracker.db").bookDao(), "islamic_"),
            Settings(app, "islamic_settings"),
        )
    }
}
