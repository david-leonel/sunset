package io.github.davidleonel.sunset.data

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** Short messages for the player (the snackbar), from anywhere in the app. Each is shown once. */
class Messages {
    private val channel = Channel<String>(Channel.BUFFERED)

    val flow: Flow<String> = channel.receiveAsFlow()

    fun say(text: String) {
        channel.trySend(text)
    }
}
