package app.stacknotes

import android.app.Application
import app.stacknotes.data.StackRepository

class StackApplication : Application() {
    val repository: StackRepository by lazy { StackRepository.get(this) }
}
