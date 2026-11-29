package app.stacknotes

import app.stacknotes.data.SampleData
import app.stacknotes.data.StackCodec
import app.stacknotes.model.Note
import app.stacknotes.model.StackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StackCodecTest {
    @Test fun `round trips every pile`() {
        val s = SampleData.state(now = 1_700_000_000_000)
        assertEquals(s, StackCodec.decode(StackCodec.encode(s)))
    }

    @Test fun `keeps quotes and unicode`() {
        val s = StackState(tasks = listOf(Note(1, "Reply “yes” to Zoë \\ \"now\"")))
        assertEquals(s, StackCodec.decode(StackCodec.encode(s)))
    }

    @Test fun `broken input decodes to null, missing piles to empty`() {
        assertNull(StackCodec.decode("not json"))
        assertEquals(StackState(), StackCodec.decode("{}"))
    }
}
