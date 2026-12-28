package app.snapvault

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.room.Room
import app.snapvault.core.ShotKind
import app.snapvault.data.Access
import app.snapvault.data.AiAnswer
import app.snapvault.data.AiServices
import app.snapvault.data.Found
import app.snapvault.data.Pictures
import app.snapvault.data.VaultDatabase
import app.snapvault.data.VaultRepository
import app.snapvault.store.Offer
import app.snapvault.store.Offers
import app.snapvault.store.PlanKind
import app.snapvault.store.ProPlan
import app.snapvault.store.Store
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

class TestClock(var time: Instant = Instant.parse("2026-12-28T10:00:00Z")) : Clock() {
    override fun instant() = time
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = error("not used")
    fun advance(duration: Duration) { time = time.plus(duration) }
}

val START: LocalDate = LocalDate.of(2026, 12, 28)

/** A photo library in memory. The address of a picture is also the key of its text. */
class FakePictures(var access: Access = Access.ALL) : Pictures {
    val library = mutableListOf<Found>()
    val texts = mutableMapOf<String, String>()
    val same = mutableMapOf<String, String>()
    private var next = 1L

    fun add(uri: String, text: String, takenAt: Instant = Instant.parse("2026-12-28T09:00:00Z")) {
        library.add(0, Found(uri, next++, takenAt))
        texts[uri] = text
    }

    override fun access() = access
    override suspend fun screenshots() = if (access == Access.NONE) emptyList() else library.toList()
    override suspend fun keep(source: Uri) = source.toString().takeIf { it in texts }?.let { Found(it, null, Instant.EPOCH) }
    override suspend fun fingerprint(uri: String) = if (uri in texts) "print of ${same[uri] ?: uri}" else null
    override fun deleteCopy(uri: String) = Unit
    override fun deleteAllCopies() = Unit
}

/** Records what would leave the phone. */
class FakeAi(var answer: (text: String, guess: ShotKind) -> AiAnswer = { _, guess -> AiAnswer(guess, emptyMap(), emptySet()) }) : AiServices {
    val sent = mutableListOf<String>()
    override suspend fun analyse(text: String, guess: ShotKind, taken: LocalDate, old: Boolean): AiAnswer {
        sent += text
        return answer(text, guess)
    }
    override suspend fun addBonus() = Unit
}

class FakeStore : Store {
    override val pro = MutableStateFlow<ProPlan?>(null)
    override val offers = MutableStateFlow<Offers>(Offers.Ready(listOf(Offer(PlanKind.YEARLY, "$29.99", trialDays = 7), Offer(PlanKind.MONTHLY, "$4.99"))))
    override val message = MutableStateFlow<String?>(null)
    override fun refresh() = Unit
    override fun buy(activity: Activity, offer: Offer) { pro.value = ProPlan(offer.plan.id) }
    override fun restore() = Unit
}

fun repository(context: Context, pictures: FakePictures, ai: AiServices = FakeAi(), store: Store = FakeStore(), clock: Clock = TestClock()) = VaultRepository(
    db = Room.inMemoryDatabaseBuilder(context, VaultDatabase::class.java).allowMainThreadQueries().build(),
    pictures = pictures,
    reader = { pictures.texts[it] },
    services = ai,
    isPro = { store.pro.value != null },
    clock = clock,
    locale = { Locale.UK },
)

/** The sample screenshots as a photo library, with real pictures. */
fun samplePictures(context: Context) = FakePictures().apply {
    SamplePictures.make(context, START).reversed().forEach { uri -> add(uri.toString(), SamplePictures.words(START).getValue(uri.lastPathSegment!!.removeSuffix(".png"))) }
}
