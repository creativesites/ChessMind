package app.chessmind.data

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class LessonStoreTest {
    private val file = File(Files.createTempDirectory("lessons").toFile(), "lessons/progress.json")
    private fun store() = FileLessonStore(file, Dispatchers.Unconfined)

    @Test
    fun progressSurvivesARestartAndIsClearedWithTheAccount() = runBlocking {
        store().update("italian") { it.copy(finished = it.finished + "e2e4 e7e5", runs = it.runs + 1) }
        val again = store()
        assertEquals(LessonProgress(finished = setOf("e2e4 e7e5"), runs = 1), again.progress.first()["italian"])
        again.update("italian") { it.copy(declined = 1) }
        assertEquals(1, again.progress.first().getValue("italian").runs)
        again.clear()
        assertEquals(emptyMap<String, LessonProgress>(), store().progress.first())
    }

    @Test
    fun aDamagedFileStartsFresh() = runBlocking {
        file.parentFile!!.mkdirs()
        file.writeText("{oops")
        assertEquals(emptyMap<String, LessonProgress>(), store().progress.first())
    }
}
