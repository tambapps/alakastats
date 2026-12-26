package com.tambapps.pokemon.alakastats.infrastructure.recorder

import com.tambapps.pokemon.alakastats.domain.recorder.VideoBattle
import com.tambapps.pokemon.alakastats.domain.recorder.VideoReadProgress
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorder
import com.tambapps.pokemon.alakastats.domain.recorder.VideoRecorderNames
import com.tambapps.pokemon.alakastats.recorder.AppleBattleVideo
import com.tambapps.pokemon.alakastats.recorder.BattleAnalyzer
import com.tambapps.pokemon.alakastats.recorder.SpriteMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.path
import io.github.vinceglb.filekit.startAccessingSecurityScopedResource
import io.github.vinceglb.filekit.stopAccessingSecurityScopedResource

/** Reads the video with AVFoundation and its text with Vision, see the recorder module */
class IosVideoRecorder : VideoRecorder {

    // made once: each sprite is prepared at several sizes
    private var sprites: SpriteMatcher? = null

    private suspend fun sprites(): SpriteMatcher = sprites ?: withContext(Dispatchers.Default) {
        SpriteMatcher(SpriteMatcher.templates(readRecorderSprites()))
    }.also { sprites = it }

    override suspend fun read(
        video: PlatformFile,
        names: VideoRecorderNames,
        onProgress: (VideoReadProgress) -> Unit,
    ): List<VideoBattle> {
        // a file picked out of the app's sandbox
        val accessing = video.startAccessingSecurityScopedResource()
        try {
            val battleVideo = AppleBattleVideo(video.path)
            try {
                val duration = battleVideo.durationSeconds
                onProgress(VideoReadProgress(0.0, duration))
                val frames = battleVideo.transcribe { seconds -> onProgress(VideoReadProgress(seconds, duration)) }
                return BattleAnalyzer(names.toRecorderNames().toDex(), sprites()).analyze(frames, battleVideo)
                    .map { it.toVideoBattle() }
            } finally {
                battleVideo.close()
            }
        } finally {
            if (accessing) video.stopAccessingSecurityScopedResource()
        }
    }
}
