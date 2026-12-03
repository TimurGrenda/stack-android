package app.stacknotes.data

import app.stacknotes.model.Note
import app.stacknotes.model.StackState

/** The notes from the design, so a fresh install has something to handle. "Erase all notes" clears them. */
object SampleData {
    private const val MIN = 60_000L
    private const val HOUR = 60 * MIN
    private const val DAY = 24 * HOUR

    fun state(now: Long) = StackState(
        tasks = listOf(
            "Buy wall anchors", "Hang the shelf", "Reply to the landlord about Friday", "Clear off the bench",
            "Print the shipping label", "Sharpen the chisels", "Back up phone photos", "Fix the squeaky door",
            "Pay the internet bill", "Water the plants",
        ).mapIndexed { i, t -> Note(i + 1L, t) },
        projects = listOf(
            "Write a tiny Forth", "Restore the old bike", "Planter box for the balcony",
            "Learn to solder SMD parts", "Scan the old notebooks",
        ).mapIndexed { i, t -> Note(i + 11L, t) },
        doneTasks = listOf(
            Note(21, "Find the 3 mm hex key", now - 10 * MIN),
            Note(22, "Charge the drill", now - HOUR),
            Note(23, "Take out the recycling", now - DAY),
        ),
        doneProjects = listOf(
            Note(31, "Build the bookshelf", now - 48 * DAY),
            Note(32, "Fix the bike lights", now - 118 * DAY),
        ),
    )
}
