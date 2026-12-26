package com.tambapps.pokemon.alakastats.recorder

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.runBlocking
import platform.posix.exit

/**
 * Reads a video for the Mac app, which runs on the JVM, without AVFoundation nor Vision: see [RecorderProtocol]. It's
 * bundled in the .app
 */
fun main() {
    val request = RecorderProtocol.decodeRequest(readln())
    stopWithTheApp()
    val answer = runBlocking {
        try {
            RecorderMessage.Battles(read(request))
        } catch (e: Exception) {
            RecorderMessage.Failure(e.message ?: "The video couldn't be read")
        }
    }
    send(answer)
    // the thread waiting for the app to stop is still there
    exit(0)
}

private suspend fun read(request: RecorderRequest): List<RecordedBattle> {
    val video = AppleBattleVideo(request.videoPath)
    try {
        val duration = video.durationSeconds
        send(RecorderMessage.Progress(0.0, duration))
        val frames = video.transcribe { seconds -> send(RecorderMessage.Progress(seconds, duration)) }
        val sprites = SpriteMatcher(SpriteMatcher.templates(request.sprites))
        return BattleAnalyzer(request.names.toDex(), sprites).analyze(frames, video)
    } finally {
        video.close()
    }
}

private fun send(message: RecorderMessage) = println(RecorderProtocol.encode(message))

/** Even when the app crashed, its end of the standard input is closed: nobody waits for the video anymore */
@OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
private fun stopWithTheApp() {
    CoroutineScope(newSingleThreadContext("app")).launch {
        while (readlnOrNull() != null) {
            // nothing more is expected
        }
        exit(1)
    }
}
