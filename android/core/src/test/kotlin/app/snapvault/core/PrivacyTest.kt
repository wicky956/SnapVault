package app.snapvault.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class PrivacyTest {
    @Test
    fun hidesCodesHoweverTheyAreWritten() {
        listOf(
            "849201 is your verification code", "Your code is 849201", "G-849201 is your Google code", "OTP: 8492", "Use 849 201 to sign in\nThis is your one-time code",
            "Your Acme security code\n849201", "Code: 849201",
        ).forEach { assertFalse(Regex("""\d{3}""").containsMatchIn(Privacy.hide(it)), Privacy.hide(it)) }
    }

    @Test
    fun hidesCardsAndPasswords() {
        assertEquals("Card [hidden] exp 12/29", Privacy.hide("Card 4242 4242 4242 4242 exp 12/29"))
        assertEquals("CVV: [hidden]", Privacy.hide("CVV: 123"))
        assertEquals("Password: [hidden]", Privacy.hide("Password: hunter2 rocks"))
        assertEquals("Wifi password is [hidden]", Privacy.hide("Wifi password is Blue-Tree-77"))
        assertEquals("Password\n[hidden]", Privacy.hide("Password\nhunter2!"))
        assertEquals("SSN [hidden]", Privacy.hide("SSN 078-05-1120"))
    }

    @Test
    fun keepsNormalText() {
        listOf(
            "Open Air, 14 June 2027, 7:30 PM", "Total $1042.10\nOrder 12345678", "Tracking 1234 5678 9012 3456", "Forgot password?", "Password reset for your account", "Flight TP 6712, gate B12",
        ).forEach { assertEquals(it, Privacy.hide(it)) }
    }
}
