package app.pwdr.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Prüft, dass ein Update die Datenbank auf dem Handy umbaut, ohne Daten zu verlieren.
 *
 * Veröffentlicht wurden die Datenbankversionen 3 (alpha.1 bis alpha.3) und 5 (ab alpha.4). Die Schemas liegen in
 * app/schemas: 5.json schreibt Room bei jedem Build, 3.json wurde aus dem Stand von v0.1.0-alpha.3 erzeugt.
 * Bei einer neuen Datenbankversion hier einen Test vom bisherigen Stand aus ergänzen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PwdrMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), PwdrDatabase::class.java)

    private val dbName = "migration-test.db"

    /**
     * Läuft nur unter Linux/macOS (CI: ubuntu-latest). Unter Windows vergleicht Room 2.8 (SupportSQLiteDriver) den
     * Datenbanknamen mit dem Pfad nur bis zum letzten '/', der Pfad hat dort aber Backslashes: jedes Öffnen scheitert.
     */
    @Before
    fun notOnWindows() {
        assumeTrue("Room-Migrationstest läuft unter Windows nicht (Pfad mit Backslashes), siehe CI", File.separatorChar == '/')
    }

    /** Ein Skitag wie in Version 3 gespeichert: Session, zwei Punkte, eine Abfahrt, ein Skigebiet mit einer Piste. */
    private fun fillVersion3(db: SupportSQLiteDatabase) {
        db.execSQL("INSERT INTO SessionEntity (id, startMs, endMs, finished) VALUES (1, 1000, 9000, 1)")
        db.execSQL(
            "INSERT INTO TrackPointEntity (id, sessionId, timeMs, lat, lon, altM, speedMs, accuracyM, gpsAltM) VALUES " +
                "(1, 1, 1000, 46.40, 7.70, 2100.0, 8.5, 4.0, 2104.0), (2, 1, 2000, 46.41, 7.71, 2090.0, 12.0, 5.0, NULL)",
        )
        db.execSQL(
            "INSERT INTO RunEntity (id, sessionId, type, startMs, endMs, distanceM, vertDownM, vertUpM, maxSpeedMs, " +
                "avgSpeedMs, name, difficulty) VALUES (1, 1, 'DOWNHILL', 1000, 9000, 1200.0, 310.0, 0.0, 19.5, 11.0, " +
                "'Standard', 'intermediate')",
        )
        db.execSQL("INSERT INTO ResortEntity VALUES ('adelboden', 'Adelboden', 46.3, 7.4, 46.5, 7.6, 5000)")
        db.execSQL(
            "INSERT INTO OsmWayEntity VALUES ('adelboden', 42, 'PISTE', 'Standard', 'intermediate', NULL, '[]', " +
                "46.3, 7.4, 46.5, 7.6)",
        )
    }

    @Test
    fun migrate3To5KeepsDataAndMatchesSchema() {
        helper.createDatabase(dbName, 3).use { fillVersion3(it) }

        // Prüft auch, dass Tabellen, Spalten und Indizes genau dem Schema 5.json entsprechen.
        val db = helper.runMigrationsAndValidate(dbName, 5, true, MIGRATION_3_4, MIGRATION_4_5)

        db.query("SELECT startMs, endMs, finished, gForce, carry, batteryStartPct, batteryEndPct FROM SessionEntity").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1000L, c.getLong(0))
            assertEquals(9000L, c.getLong(1))
            assertEquals(1, c.getInt(2))
            for (i in 3..6) assertTrue("Spalte $i soll leer sein", c.isNull(i))
        }
        db.query("SELECT altM, gpsAltM, gMax, gMean FROM TrackPointEntity ORDER BY timeMs").use { c ->
            assertEquals(2, c.count)
            c.moveToFirst()
            assertEquals(2100.0, c.getDouble(0), 0.0)
            assertEquals(2104.0, c.getDouble(1), 0.0)
            assertTrue(c.isNull(2) && c.isNull(3))
        }
        db.query("SELECT name, difficulty, vertDownM, maxG, avgG FROM RunEntity").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Standard", c.getString(0))
            assertEquals("intermediate", c.getString(1))
            assertEquals(310.0, c.getDouble(2), 0.0)
            assertTrue(c.isNull(3) && c.isNull(4))
        }
        db.query("SELECT COUNT(*) FROM OsmWayEntity").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
        }
        db.close()
    }

    /** Wie die App nach dem Update: Room öffnet die alte Datei mit allen Migrationen und liest über die DAOs. */
    @Test
    fun appOpensVersion3DatabaseAfterUpdate() {
        helper.createDatabase(dbName, 3).use { fillVersion3(it) }

        val context = ApplicationProvider.getApplicationContext<Context>()
        val room = Room.databaseBuilder(context, PwdrDatabase::class.java, dbName)
            .addMigrations(*ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                val session = room.sessions().get(1)
                assertNotNull(session)
                assertEquals(9000L, session!!.endMs)
                assertNull(session.gForce)
                val points = room.points().forSession(1)
                assertEquals(listOf(1000L, 2000L), points.map { it.timeMs })
                assertNull(points[1].gpsAltM)
                assertNotNull(room.osm().resort("adelboden"))
                assertEquals(1, room.runs().downhillsSince(0).size)
            }
        } finally {
            room.close()
        }
    }
}
