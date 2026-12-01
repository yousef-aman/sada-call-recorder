package app.sada.data

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class MigrationTest {
    private fun run(migrate: (SupportSQLiteDatabase) -> Unit): List<String> {
        val statements = mutableListOf<String>()
        val db = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SupportSQLiteDatabase::class.java)) { _, method, args ->
            check(method.name == "execSQL" && args?.size == 1) { "Unexpected call ${method.name}" }
            statements += args!![0] as String
            null
        } as SupportSQLiteDatabase
        migrate(db)
        return statements
    }

    @Test
    fun version3OnlyAddsTheOwnershipColumnAndKeepsEveryRow() {
        val migration = AppDatabase.MIGRATION_2_3

        assertEquals(2, migration.startVersion)
        assertEquals(3, migration.endVersion)
        // Rows from before this version were all recorded by this app
        assertEquals(
            listOf("ALTER TABLE recordings ADD COLUMN ownedByApp INTEGER NOT NULL DEFAULT 1"),
            run(migration::migrate),
        )
    }

    @Test
    fun version2MigrationIsUnchanged() {
        assertEquals(
            listOf(
                "ALTER TABLE recordings ADD COLUMN youSpeechMs INTEGER",
                "ALTER TABLE recordings ADD COLUMN themSpeechMs INTEGER",
            ),
            run(AppDatabase.MIGRATION_1_2::migrate),
        )
    }
}
