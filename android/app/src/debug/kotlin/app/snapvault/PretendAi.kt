package app.snapvault

import app.snapvault.core.Field
import app.snapvault.core.ShotKind
import app.snapvault.core.ShotReader
import app.snapvault.core.text
import app.snapvault.data.AiAnswer
import app.snapvault.data.AiServices
import java.time.LocalDate
import kotlinx.coroutines.delay

/** Gives the phone's own reading back, so that testers can use every screen without the server. */
class PretendAi(private val delayMillis: Long = 1_200) : AiServices {
    override suspend fun analyse(text: String, guess: ShotKind, taken: LocalDate, old: Boolean): AiAnswer {
        delay(delayMillis)
        val reading = ShotReader.read(text, taken, dayFirst = true)
        val fields = Field.entries.associateWith { reading.details.text(it) }
        return AiAnswer(reading.kind, fields, reading.details.filterValues { !it.sure }.keys)
    }

    override suspend fun addBonus() = delay(delayMillis / 4)
}
