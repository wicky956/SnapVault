package app.snapvault.core

/** One piece of information that can be read from a screenshot. */
enum class Field(val label: String) {
    NAME("Name"),
    DATE("Date"),
    TIME("Time"),
    PLACE("Place"),
    ADDRESS("Address"),
    HOURS("Hours"),
    PRICE("Price"),
    SHOP("Shop"),
    TOTAL("Total"),
    ROUTE("Route"),
    GATE("Gate"),
    SEAT("Seat"),
    ASKED_BY("Asked by"),
    LINK("Link"),
    PHONE("Phone"),
    EMAIL("Email"),
}

/** The main thing to do with a screenshot of a type. */
enum class MainAction(val label: String) {
    MAP("Open in Maps"),
    SHOPPING("Add to shopping list"),
    CALENDAR("Add to calendar"),
    REMINDER("Set reminder"),
    RECEIPTS("Save to receipts"),
    COPY("Copy text"),
}

/** What a screenshot shows. [title] is the field that gives the screenshot its name. */
enum class ShotKind(val label: String, val plural: String, val title: Field, val fields: List<Field>, val action: MainAction) {
    PLACE("Place", "Places", Field.NAME, listOf(Field.NAME, Field.ADDRESS, Field.HOURS, Field.PHONE), MainAction.MAP),
    PRODUCT("Product", "Products", Field.NAME, listOf(Field.NAME, Field.PRICE, Field.SHOP), MainAction.SHOPPING),
    EVENT("Event", "Events", Field.NAME, listOf(Field.NAME, Field.DATE, Field.TIME, Field.PLACE), MainAction.CALENDAR),
    FLIGHT("Flight", "Flights", Field.ROUTE, listOf(Field.ROUTE, Field.DATE, Field.TIME, Field.GATE, Field.SEAT), MainAction.CALENDAR),
    TASK("Task", "Tasks", Field.NAME, listOf(Field.NAME, Field.DATE, Field.ASKED_BY), MainAction.REMINDER),
    RECEIPT("Receipt", "Receipts", Field.SHOP, listOf(Field.SHOP, Field.TOTAL, Field.DATE), MainAction.RECEIPTS),
    OTHER("Other", "Other", Field.NAME, listOf(Field.NAME, Field.LINK, Field.PHONE, Field.EMAIL), MainAction.COPY),
}

/**
 * The value of a field. Dates are saved as 2027-06-14 and times as 19:30. When [sure] is false,
 * the app asks the person to check it.
 */
data class Detail(val value: String, val sure: Boolean = true, val byHand: Boolean = false)

typealias Details = Map<Field, Detail>

fun Details.text(field: Field): String? = this[field]?.value
