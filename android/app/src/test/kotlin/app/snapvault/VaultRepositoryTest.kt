package app.snapvault

import android.net.Uri
import app.snapvault.core.Detail
import app.snapvault.core.Field
import app.snapvault.core.ShotKind
import app.snapvault.core.text
import app.snapvault.data.AiAnswer
import app.snapvault.data.Folder
import app.snapvault.data.LimitException
import app.snapvault.data.RefusedException
import app.snapvault.store.ProPlan
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class VaultRepositoryTest {
    private val pictures = FakePictures()
    private val ai = FakeAi()
    private val store = FakeStore()
    private val clock = TestClock()
    private val vault = repository(RuntimeEnvironment.getApplication(), pictures, ai, store, clock)

    private val concert = "Open Air\n14 June 2027\n7:30 PM\nRiver Park\nGet tickets"
    private val lamp = "Arc floor lamp\n$89.00\nAdd to cart"
    private suspend fun only() = vault.shots.first().single()

    @Test
    fun readsEachPictureOnceAndNewestFirst() = runBlocking {
        pictures.add("a", concert)
        pictures.add("b", lamp)
        pictures.add("copy", lamp)
        pictures.same["copy"] = "b"
        assertEquals(listOf("copy", "a"), vault.scan(most = 3).map { it.uri })
        assertEquals(emptyList<Any>(), vault.scan())
        assertFalse(vault.hasMore())
        assertEquals(ShotKind.EVENT, vault.shots.first().first { it.uri == "a" }.kind)

        pictures.add("c", "Hello there")
        pictures.add("d", "Good morning")
        assertEquals("the newest comes first when there are too many", listOf("d"), vault.scan(most = 1).map { it.uri })
        assertTrue(vault.hasMore())
    }

    @Test
    fun aRemovedScreenshotDoesNotComeBack() = runBlocking {
        pictures.add("a", concert)
        vault.scan()
        vault.remove(listOf(only().id))
        assertEquals(emptyList<Any>(), vault.scan())
        assertEquals(emptySet<Long>(), vault.search("river"))
    }

    @Test
    fun sharingAKnownPictureOpensIt() = runBlocking {
        pictures.texts["shared"] = concert
        val first = vault.addPictures(listOf(Uri.parse("shared"), Uri.parse("not a picture"))).single()
        assertEquals(first.id, vault.addPictures(listOf(Uri.parse("shared"))).single().id)
        assertEquals("Open Air", only().title)
    }

    @Test
    fun theAiGetsCleanTextOnceAndNeverOverwritesHandWork() = runBlocking {
        pictures.add("a", "$lamp\nCard 4242 4242 4242 4242")
        val id = vault.scan().single().id
        vault.setField(id, Field.NAME, "Lamp for the hall")
        ai.answer = { _, _ -> AiAnswer(ShotKind.PRODUCT, mapOf(Field.NAME to "Arc lamp", Field.PRICE to "$89.00", Field.SHOP to "Halden"), setOf(Field.SHOP)) }
        vault.analyse(id)
        vault.analyse(id)
        assertEquals(1, ai.sent.size)
        assertFalse("4242" in ai.sent.single())
        val shot = only()
        assertEquals("Lamp for the hall", shot.title)
        assertEquals(Detail("Halden", sure = false), shot.details[Field.SHOP])
        assertEquals(19, vault.analysesLeft(vault.settings.first(), pro = false))
        assertEquals(setOf(id), vault.search("halden"))
    }

    @Test
    fun theFreeAnalysesEndAndComeBackNextMonth() = runBlocking {
        repeat(27) { pictures.add("$it", "$lamp number $it") }
        val ids = vault.scan().map { it.id }
        ids.take(20).forEach { vault.analyse(it) }
        assertThrows(LimitException::class.java) { runBlocking { vault.analyse(ids[20]) } }
        vault.addBonus()
        assertEquals(5, vault.analysesLeft(vault.settings.first(), pro = false))
        vault.addBonus()
        assertFalse(vault.canGetBonus(vault.settings.first()))
        clock.advance(Duration.ofDays(5))
        assertEquals(20, vault.analysesLeft(vault.settings.first(), pro = false))
        assertTrue(vault.canGetBonus(vault.settings.first()))
    }

    @Test
    fun proReadsOldOnesWithoutUsingTheMonthAndSkipsRefusedOnes() = runBlocking {
        repeat(3) { pictures.add("$it", "$lamp number $it") }
        vault.scan()
        vault.updateSettings { it.copy(aiOn = true) }
        assertFalse(vault.readOldOnes(10))
        assertEquals(0, ai.sent.size)
        store.pro.value = ProPlan("t")
        ai.answer = { text, guess -> if ("number 1" in text) throw RefusedException("no") else AiAnswer(guess, emptyMap(), emptySet()) }
        assertFalse(vault.readOldOnes(10))
        assertTrue(vault.shots.first().all { it.analysed })
        assertEquals(300, vault.analysesLeft(vault.settings.first(), pro = true))
    }

    @Test
    fun newOnesGoToTheAiOnlyWhenAllowed() = runBlocking {
        pictures.add("a", concert)
        val added = vault.scan()
        vault.readNew(added)
        assertEquals(0, ai.sent.size)
        vault.updateSettings { it.copy(aiOn = true) }
        vault.readNew(added)
        assertEquals(1, ai.sent.size)
    }

    @Test
    fun aCorrectedTypeReadsItsOwnFieldsAgain() = runBlocking {
        pictures.add("a", concert)
        val id = vault.scan().single().id
        assertFalse(vault.setField(id, Field.DATE, "soon"))
        vault.setKind(id, ShotKind.TASK)
        assertEquals("2027-06-14", only().details.text(Field.DATE))
        assertNull(only().details[Field.TIME])
        vault.analyse(id)
        assertEquals("the AI does not change a type set by hand", ShotKind.TASK, only().kind)
        assertEquals(setOf(id), vault.search("tasks"))
        assertEquals(emptySet<Long>(), vault.search("events"))
    }

    @Test
    fun findsWordsInTheTextTheDetailsAndFolderNames() = runBlocking {
        pictures.add("a", concert)
        pictures.add("b", lamp)
        val (b, a) = vault.scan().map { it.id }
        assertEquals(setOf(a), vault.search("riv open"))
        assertEquals(emptySet<Long>(), vault.search("river lamp"))
        assertEquals(setOf(a, b), vault.search("river lamps", wide = true))
        assertNull(vault.search("  \"*"))
        val folder = vault.createFolder("Summer trip")
        vault.putInFolder(folder, listOf(a, b))
        assertEquals(setOf(a, b), vault.search("summer"))
        vault.takeFromFolder(folder, listOf(b))
        assertEquals(setOf(a), vault.search("summer"))
    }

    @Test
    fun foldersMergeAndKeepTheScreenshots() = runBlocking {
        pictures.add("a", concert)
        pictures.add("b", lamp)
        val (b, a) = vault.scan().map { it.id }
        vault.putInFolder(Folder.Role.SHOPPING, b)
        vault.putInFolder(Folder.Role.SHOPPING, b)
        val trip = vault.createFolder(" Trip ")
        vault.putInFolder(trip, listOf(a, b))
        val (shopping, other) = vault.folders.first()
        assertEquals("Shopping list" to "Trip", shopping.name to other.name)
        vault.mergeFolders(other, shopping)
        assertEquals(mapOf(shopping.id to setOf(a, b)), vault.inFolders.first().mapValues { it.value.toSet() })
        vault.deleteFolder(vault.folders.first().single())
        assertEquals(2, vault.shots.first().size)
        assertEquals(emptySet<Long>(), vault.search("trip"))
    }

    @Test
    fun aReminderIsReplacedAndGoesWithItsScreenshot() = runBlocking {
        pictures.add("a", concert)
        val id = vault.scan().single().id
        val at = Instant.parse("2027-06-14T09:00:00Z")
        val first = vault.setReminder(id, "Buy tickets", at)
        val second = vault.setReminder(id, "Go", at.plusSeconds(60))
        assertEquals(first.id, second.id)
        assertEquals("Go", vault.reminders.first().single().title)
        val shot = JSONObject(vault.exportJson()).getJSONArray("screenshots").getJSONObject(0)
        assertEquals("2027-06-14", shot.getJSONObject("details").getString("Date"))
        vault.remove(listOf(id))
        assertEquals(emptyList<Any>(), vault.reminders.first())
    }

    @Test
    fun deletingEverythingStartsOver() = runBlocking {
        pictures.add("a", concert)
        vault.updateSettings { it.copy(welcomed = true) }
        vault.remove(vault.scan().map { it.id })
        vault.deleteEverything()
        assertFalse(vault.settings.first().welcomed)
        assertEquals(1, vault.scan().size)
    }

    @Test
    fun searchStaysFastWith5000Screenshots() = runBlocking {
        repeat(5_000) { pictures.add("$it", "Shop number $it\nTotal $${it}.00\nThank you for your visit on Mill Street and see you again soon") }
        vault.scan(5_000)
        val start = System.nanoTime()
        assertEquals(1, vault.search("number 4321")!!.size)
        val millis = (System.nanoTime() - start) / 1_000_000
        assertTrue("took $millis ms", millis < 300)
    }
}
