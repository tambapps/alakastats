package com.tambapps.pokemon.alakastats.infrastructure.recorder

import com.tambapps.pokemon.alakastats.domain.recorder.VideoReadProgress
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorderNames
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** With a shell script instead of the native program */
class MacVideoRecorderTest {

    private val dir = createTempDirectory("recorder").toFile()
    private val video = PlatformFile(File(dir, "un combat.mp4"))
    private val names = VideoRecorderNames(listOf("salamence" to "Drattak"), emptyList(), emptyList(), emptyList())
    private val progress = mutableListOf<VideoReadProgress>()

    @AfterTest
    fun deleteFiles() {
        dir.deleteRecursively()
    }

    private fun recorder(script: String) = MacVideoRecorder(File(dir, "program").apply {
        writeText("#!/bin/sh\nread -r request\n$script\n")
        setExecutable(true)
    })

    @Test
    fun givesTheBattlesRead() = runBlocking {
        val battles = recorder(
            """
            case "${'$'}request" in *"un combat.mp4"*Drattak*) ;; *) exit 1 ;; esac
            echo '{"type":"progress","seconds":3.5,"durationSeconds":10.0}'
            echo '{"type":"battles","battles":[{"startSeconds":1.0,"endSeconds":9.0,"format":"Combat privé","player":{"name":"Noslen","team":[],"picks":["salamence"],"leads":[]},"opponent":{"name":null,"revealed":[],"leads":[]},"winner":"PLAYER","winnerSource":null,"events":[],"warnings":[]}]}'
            """.trimIndent()
        ).read(video, names, progress::add)
        assertEquals(listOf(VideoReadProgress(3.5, 10.0)), progress)
        assertEquals("Combat privé", battles.single().format)
        assertEquals(listOf("salamence"), battles.single().playerPicks)
    }

    @Test
    fun tellsWhyTheVideoCouldNotBeRead() = runBlocking {
        val failure = assertFailsWith<IllegalStateException> {
            recorder("""echo '{"type":"failure","message":"no video track"}'""").read(video, names, progress::add)
        }
        assertEquals("no video track", failure.message)
    }

    @Test
    fun failsWhenTheProgramCrashes() = runBlocking<Unit> {
        assertFailsWith<IOException> { recorder("exit 3").read(video, names, progress::add) }
    }

    @Test
    fun stopsTheProgramWhenCancelled() = runBlocking {
        val pid = File(dir, "pid")
        val started = CompletableDeferred<Unit>()
        val reading = async(Dispatchers.Default) {
            // exec, for the script to be the process that's stopped
            recorder("echo $$ > '$pid'\necho '{\"type\":\"progress\",\"seconds\":0,\"durationSeconds\":1}'\nexec sleep 60")
                .read(video, names) { started.complete(Unit) }
        }
        withTimeout(20_000) {
            started.await()
            val process = ProcessHandle.of(pid.readText().trim().toLong()).get()
            assertTrue(process.isAlive)
            reading.cancelAndJoin()
            process.onExit().get()
            assertFalse(process.isAlive)
        }
    }
}
