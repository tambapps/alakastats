package com.tambapps.pokemon.alakastats.infrastructure.recorder

import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattle
import com.tambapps.pokemon.alakastats.domain.recorder.VideoReadProgress
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorder
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorderNames
import com.tambapps.pokemon.alakastats.macos.isMacOs
import com.tambapps.pokemon.alakastats.recorder.RecorderMessage
import com.tambapps.pokemon.alakastats.recorder.RecorderProtocol
import com.tambapps.pokemon.alakastats.recorder.RecorderRequest
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Has the video read by the native program of the recorder module, bundled in the app: AVFoundation and Vision aren't
 * reachable from the JVM. A program by video, stopped when the reading is cancelled
 */
internal class MacVideoRecorder(private val program: File) : VideoRecorder {

    override suspend fun read(
        video: PlatformFile,
        names: VideoRecorderNames,
        onProgress: (VideoReadProgress) -> Unit,
    ): List<VideoBattle> = withContext(Dispatchers.IO) {
        val request = RecorderRequest(video.path, names.toRecorderNames(), readRecorderSprites())
        val process = ProcessBuilder(program.path)
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start()
        coroutineScope {
            // waiting for a line can't be cancelled: stopping the program ends it. Undispatched to be there from the start
            val stopper = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    process.destroy()
                }
            }
            try {
                ask(process, request, onProgress)
            } catch (e: IOException) {
                ensureActive()
                throw IOException("The video reader stopped unexpectedly", e)
            } finally {
                stopper.cancel()
            }
        }
    }

    private fun CoroutineScope.ask(
        process: Process,
        request: RecorderRequest,
        onProgress: (VideoReadProgress) -> Unit,
    ): List<VideoBattle> {
        // left open: the program stops once it's closed
        process.outputStream.apply {
            write((RecorderProtocol.encode(request) + "\n").encodeToByteArray())
            flush()
        }
        val answers = process.inputStream.bufferedReader()
        while (true) {
            val line = answers.readLine()
            ensureActive()
            if (line == null) throw IOException("No answer")
            when (val message = RecorderProtocol.decodeMessage(line)) {
                is RecorderMessage.Progress -> onProgress(VideoReadProgress(message.seconds, message.durationSeconds))
                is RecorderMessage.Battles -> return message.battles.map { it.toVideoBattle() }
                is RecorderMessage.Failure -> error(message.message)
            }
        }
    }

    companion object {
        /** The program the build puts in the app's resources (see build.gradle.kts), null if there's none */
        fun bundledProgram(): File? = System.getProperty("compose.application.resources.dir")
            ?.let { File(it, "alakastats-recorder") }
            ?.takeIf { isMacOs && it.canExecute() }
    }
}
