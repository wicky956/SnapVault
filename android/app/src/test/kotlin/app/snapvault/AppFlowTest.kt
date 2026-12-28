package app.snapvault

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.os.Looper
import android.provider.CalendarContract
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.work.testing.WorkManagerTestInitHelper
import app.snapvault.core.Field
import app.snapvault.core.ShotKind
import app.snapvault.core.text
import app.snapvault.data.Access
import app.snapvault.ui.AppParts
import app.snapvault.ui.Screen
import app.snapvault.ui.SnapVaultUi
import app.snapvault.ui.VaultViewModel
import java.io.File
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Walks through the app as a person does. Set the environment variable SHOTS to a folder to also save pictures of the screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class AppFlowTest {
    @get:Rule
    val ui = createAndroidComposeRule<ComponentActivity>()
    private val store = FakeStore()
    private lateinit var pictures: FakePictures
    private lateinit var model: VaultViewModel
    private val vault get() = (model.screen.value as Screen.Ready).vault

    @Before
    fun open() {
        shadowOf(ui.activity.application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        WorkManagerTestInitHelper.initializeTestWorkManager(ui.activity)
        pictures = samplePictures(ui.activity)
        model = VaultViewModel(repository(ui.activity, pictures, PretendAi(delayMillis = 0), store), store)
        ui.setContent { SnapVaultUi(model, AppParts(store)) }
    }

    private fun shows(text: String) = ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String) = waitFor("\"$text\"") { shows(text) }

    /** The test clock of the main thread stands still by itself, so it is moved on here. */
    private fun waitFor(what: String, condition: () -> Boolean) = ui.waitUntil(what, 10_000) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        condition()
    }
    private fun SemanticsNode.isInsideScroll() = generateSequence(parent) { it.parent }.any { SemanticsActions.ScrollBy in it.config }

    private fun tap(text: String, last: Boolean = false) {
        waitFor(text)
        val all = ui.onAllNodesWithText(text)
        val node = all[if (last) all.fetchSemanticsNodes().lastIndex else 0]
        if (node.fetchSemanticsNode().isInsideScroll()) node.performScrollTo()
        node.performClick()
        ui.waitForIdle()
    }

    private fun scrollTo(text: String) = ui.onNode(hasScrollToNodeAction() and !androidx.compose.ui.test.hasAnyAncestor(hasScrollToNodeAction())).performScrollToNode(hasText(text))
    private fun back() = ui.onNodeWithContentDescription("Back").performClick().also { ui.waitForIdle() }

    private fun shot(name: String) {
        val folder = System.getenv("SHOTS") ?: return
        val bitmap = ui.onRoot().captureToImage().asAndroidBitmap()
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun start() {
        waitFor("Get started")
        ui.mainClock.advanceTimeBy(1_000)
        shot("1-welcome")
        tap("Get started")
        waitFor("AI details")
        shot("2-questions")
        tap("Skip for now")
        waitFor("Look what I found")
        waitFor("the end of the scan") { !model.scan.value.running && vault.shots.size == 8 }
    }

    @Test
    fun fromTheFirstScanToTheCalendar() {
        start()
        shot("3-first-scan")
        assertEquals(8, vault.shots.size)
        tap("Go to my library")
        waitFor("8 new ones")
        shot("4-library")
        scrollTo("Greenleaf Market")
        shot("4b-library-more")

        scrollTo("Nori House")
        tap("Nori House")
        waitFor("12 Mill Street, Brooklyn")
        shot("5-place")
        back()
        waitFor("Your screenshots are sorted.")
        shot("6-upgrade")
        back()

        waitFor("Nori House")
        scrollTo("Your screenshots")
        waitFor("7 new ones")
        scrollTo("Open Air")
        tap("Open Air", last = true)
        waitFor("River Park")
        tap("Read more details with AI")
        waitFor("Details read by AI")
        shot("7-event")
        tap("Add to calendar")
        val intent = shadowOf(ui.activity.application).nextStartedActivity
        assertEquals(Intent.ACTION_INSERT, intent.action)
        assertEquals("Open Air", intent.getStringExtra(CalendarContract.Events.TITLE))
        assertEquals(19, vault.analysesLeft)
    }

    @Test
    fun correctsATypeAndAField() {
        start()
        val receipt = vault.shots.first { it.kind == ShotKind.RECEIPT }
        assertEquals("$42.10", receipt.details.text(Field.TOTAL))
        model.open(receipt.id, act = false)
        waitFor("$42.10")
        model.setField(receipt.id, Field.TOTAL, "$40.00")
        waitFor("$40.00")
        tap("Save to receipts")
        waitFor("In Receipts")
        tap("Product")
        waitFor("Add to shopping list")
        assertEquals(ShotKind.PRODUCT, vault.shot(receipt.id)!!.kind)
        tap("Remove from SnapVault")
        tap("Remove")
        waitFor("one less") { vault.shots.size == 7 }
    }

    @Test
    fun setsAReminder() {
        start()
        val task = vault.shots.first { it.kind == ShotKind.TASK }
        // As from the button on a notification: the reminder page opens right away.
        model.open(task.id, act = true)
        waitFor("Save reminder")
        shot("8-reminder")
        tap("Tomorrow morning".takeIf(::shows) ?: "On the day")
        tap("Save reminder")
        waitFor("Reminder tomorrow at")
        shot("8b-reminder-set")
        assertEquals("2026-12-29T09:00:00Z", vault.reminder(task.id)!!.at.toString())
    }

    @Test
    fun searchesAndSearchesWider() {
        start()
        tap("Go to my library")
        tap("Search")
        waitFor("Try one of these")
        shot("9-search")
        ui.onNode(hasSetTextAction()).performTextInput("ramen brooklyn")
        waitFor("1 screenshot")
        ui.onNode(hasSetTextAction()).performTextReplacement("ramen lamp")
        waitFor("I found no screenshot")
        shot("9b-none")
        tap("Search wider")
        waitFor("2 screenshots with some")
        shot("9c-wide")
    }

    @Test
    fun selectsSeveralForANewFolder() {
        start()
        tap("Go to my library")
        tap("Select")
        scrollTo("Greenleaf Market")
        tap("Greenleaf Market")
        scrollTo("Nori House")
        tap("Nori House")
        waitFor("2 selected")
        shot("10-select")
        // Text fields in dialogs never come to rest in Robolectric, so the typing is left out here and below.
        model.createFolder("Weekend", vault.shots.filter { it.kind == ShotKind.RECEIPT || it.kind == ShotKind.PLACE }.map { it.id })
        tap("Folders")
        waitFor("Weekend")
        shot("11-folders")
        tap("Weekend")
        waitFor("Nori House")
        model.renameFolder(vault.folders.single(), "Saturday")
        waitFor("Saturday")
        shot("12-folder")
    }

    @Test
    fun withoutAccessItExplainsHowToAddScreenshots() {
        pictures.access = Access.NONE
        tap("Get started")
        tap("Skip for now")
        waitFor("No screenshots yet")
        shot("13-empty")
        tap("Go to my library")
        waitFor("How to take a screenshot")
        model.addPictures(listOf(android.net.Uri.parse(pictures.library.first().uri)))
        waitFor("Open Air")
        assertEquals(1, vault.shots.size)
    }

    @Test
    fun theLimitOpensTheUpgradePageAndProLiftsIt() {
        start()
        tap("Go to my library")
        model.updateSettings { it.copy(month = "2026-12", analysesUsed = 20, firstOffered = true) }
        val lamp = vault.shots.first { it.kind == ShotKind.PRODUCT }
        model.open(lamp.id, act = false)
        waitFor("You have used this month's free AI analyses.")
        tap("See Pro")
        waitFor("Start free trial")
        tap("Start free trial")
        waitFor("You have Pro")
        shot("14-pro")
        back()
        waitFor("Read more details with AI")
        back()
        tap("Settings")
        waitFor("SnapVault Pro is active")
        shot("15-settings")
        tap("Delete everything")
        tap("Delete")
        waitFor("Get started")
        assertTrue(shows("Find any screenshot"))
    }
}
