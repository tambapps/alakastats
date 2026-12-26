@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.tambapps.pokemon.alakastats.recorder

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.autoreleasepool
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.useContents
import kotlinx.cinterop.value
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAssetImageGenerator
import platform.AVFoundation.AVAssetReader
import platform.AVFoundation.AVAssetReaderStatusFailed
import platform.AVFoundation.AVAssetReaderTrackOutput
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.duration
import platform.AVFoundation.tracksWithMediaType
import platform.CoreFoundation.CFDataCreateMutable
import platform.CoreFoundation.CFDataGetBytePtr
import platform.CoreFoundation.CFDataGetLength
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringCreateWithCString
import platform.CoreFoundation.kCFStringEncodingUTF8
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextGetData
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageCreateWithImageInRect
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreMedia.CMSampleBufferGetImageBuffer
import platform.CoreMedia.CMSampleBufferGetPresentationTimeStamp
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.CoreVideo.CVPixelBufferRef
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.NSError
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.numberWithUnsignedInt
import platform.ImageIO.CGImageDestinationAddImage
import platform.ImageIO.CGImageDestinationCreateWithData
import platform.ImageIO.CGImageDestinationFinalize
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRecognizeTextRequest
import platform.Vision.VNRecognizedText
import platform.Vision.VNRecognizedTextObservation
import platform.Vision.VNRequestTextRecognitionLevelAccurate

/**
 * A video file read with AVFoundation, its text with Vision: on iOS, and on a Mac
 *
 * Call [close] once done
 */
class AppleBattleVideo(path: String, private val workers: Int = 6) : BattleVideo {

    private val asset = AVURLAsset(uRL = NSURL.fileURLWithPath(path), options = null)
    private val generator = AVAssetImageGenerator(asset).apply {
        requestedTimeToleranceBefore = CMTimeMake(0, 600)
        requestedTimeToleranceAfter = CMTimeMake(0, 600)
        appliesPreferredTrackTransform = true
    }

    /** the last frame grabbed, several boxes of a frame being read in a row */
    private var lastFrame: Pair<Double, CGImageRef>? = null

    override val durationSeconds: Double = CMTimeGetSeconds(asset.duration)

    override suspend fun transcribe(intervalSeconds: Double, onProgress: (Double) -> Unit): List<FrameText> =
        withContext(Dispatchers.Default) {
            val track = asset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack
                ?: throw IllegalArgumentException("no video track")
            val reader = AVAssetReader(asset = asset, error = null)
            val output = AVAssetReaderTrackOutput(
                track = track,
                // the key kCVPixelBufferPixelFormatTypeKey
                outputSettings = mapOf<Any?, Any?>("PixelFormatType" to NSNumber.numberWithUnsignedInt(kCVPixelFormatType_32BGRA)),
            )
            reader.addOutput(output)
            check(reader.startReading()) { "cannot read the video: ${reader.error?.localizedDescription}" }

            coroutineScope {
                val slots = Semaphore(workers)
                val frames = mutableListOf<Deferred<FrameText>>()
                var nextT = 0.0
                while (true) {
                    // cancelled, e.g. the user stopped it
                    if (!isActive) {
                        reader.cancelReading()
                        ensureActive()
                    }
                    val sample = output.copyNextSampleBuffer() ?: break
                    val t = CMTimeGetSeconds(CMSampleBufferGetPresentationTimeStamp(sample))
                    val pixels = CMSampleBufferGetImageBuffer(sample)
                    if (t < nextT || pixels == null) {
                        CFRelease(sample)
                        continue
                    }
                    while (nextT <= t) nextT += intervalSeconds
                    onProgress(t)
                    try {
                        slots.acquire()
                    } catch (e: CancellationException) {
                        CFRelease(sample)
                        reader.cancelReading()
                        throw e
                    }
                    frames += async {
                        try {
                            FrameText(t, retrying { readText(pixels) })
                        } finally {
                            CFRelease(sample)
                            slots.release()
                        }
                    }
                    // Vision loads its models for the first frame, which fails at times when asked for several at once
                    if (frames.size == 1) {
                        try {
                            frames.single().join()
                        } catch (e: CancellationException) {
                            reader.cancelReading()
                            throw e
                        }
                    }
                }
                check(reader.status != AVAssetReaderStatusFailed) { "reading failed: ${reader.error?.localizedDescription}" }
                frames.awaitAll().sortedBy { it.t }
            }
        }

    override suspend fun whiteShare(t: Double, box: Box): Double = withContext(Dispatchers.Default) {
        crop(t, box)?.let { image ->
            try {
                whiteShare(image)
            } finally {
                CGImageRelease(image)
            }
        } ?: 0.0
    }

    override suspend fun cropPng(t: Double, box: Box): ByteArray? = withContext(Dispatchers.Default) {
        crop(t, box)?.let { image ->
            try {
                png(image)
            } finally {
                CGImageRelease(image)
            }
        }
    }

    override suspend fun pixels(t: Double, box: Box): Pixels? = withContext(Dispatchers.Default) {
        crop(t, box)?.let { image ->
            try {
                pixels(image)
            } finally {
                CGImageRelease(image)
            }
        }
    }

    // a frame is opaque: its colors multiplied by the alpha are the colors themselves
    private fun pixels(image: CGImageRef): Pixels? {
        val width = CGImageGetWidth(image)
        val height = CGImageGetHeight(image)
        val colorSpace = CGColorSpaceCreateDeviceRGB()
        val context = CGBitmapContextCreate(
            data = null, width = width, height = height, bitsPerComponent = 8u, bytesPerRow = width * 4u,
            space = colorSpace, bitmapInfo = CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value,
        )
        try {
            CGContextDrawImage(context, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), image)
            val data: CPointer<UByteVar> = CGBitmapContextGetData(context)?.reinterpret() ?: return null
            return Pixels(width.toInt(), height.toInt(), data.readBytes((width * height * 4u).toInt()))
        } finally {
            CGContextRelease(context)
            CGColorSpaceRelease(colorSpace)
        }
    }

    // only on a part of a frame: read with French, the French text would be misread (e.g. "1.791.112", "！")
    override suspend fun readJapanese(t: Double, box: Box): List<String> = withContext(Dispatchers.Default) {
        crop(t, box)?.let { image ->
            try {
                retrying {
                    recognize("ja-JP", VNImageRequestHandler(cGImage = image, options = emptyMap<Any?, Any?>())) { result ->
                        (result.topCandidates(1u).firstOrNull() as? VNRecognizedText)?.string
                    }
                }
            } catch (_: TextNotReadException) {
                null // only for a name, which the French text has another reading of
            } finally {
                CGImageRelease(image)
            }
        }.orEmpty()
    }

    fun close() {
        lastFrame?.let { CGImageRelease(it.second) }
        lastFrame = null
    }

    private fun readText(pixels: CVPixelBufferRef): List<TextLine> =
        recognize("fr-FR", VNImageRequestHandler(cVPixelBuffer = pixels, options = emptyMap<Any?, Any?>())) { result ->
            val best = result.topCandidates(1u).firstOrNull() as? VNRecognizedText ?: return@recognize null
            result.boundingBox.useContents {
                TextLine(
                    text = best.string,
                    x = origin.x, y = 1 - origin.y - size.height, w = size.width, h = size.height,
                    confidence = best.confidence.toDouble(),
                )
            }
        }

    private class TextNotReadException(message: String) : Exception(message)

    /**
     * Vision fails at times, mostly while it loads its models. Once it keeps failing, the reading fails too: a frame not
     * read isn't a frame without text, battles would be cut or missed without telling
     */
    private suspend fun <T> retrying(read: () -> T): T {
        repeat(READ_RETRIES) { retry ->
            try {
                return read()
            } catch (_: TextNotReadException) {
                delay(500L * (retry + 1))
            }
        }
        return read()
    }

    /** @throws TextNotReadException when Vision fails, which isn't finding no text */
    private fun <T : Any> recognize(
        language: String,
        handler: VNImageRequestHandler,
        transform: (VNRecognizedTextObservation) -> T?,
    ): List<T> = autoreleasepool { // frees the Objective-C objects Vision makes for each frame
        val request = VNRecognizeTextRequest().apply {
            recognitionLevel = VNRequestTextRecognitionLevelAccurate
            recognitionLanguages = listOf(language)
            usesLanguageCorrection = false
        }
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            if (!handler.performRequests(listOf(request), error.ptr)) {
                throw TextNotReadException(
                    "The text of the video couldn't be read, try again (${error.value?.localizedDescription})",
                )
            }
        }
        request.results.orEmpty().mapNotNull { result -> (result as? VNRecognizedTextObservation)?.let(transform) }
    }

    private fun frame(t: Double): CGImageRef? {
        lastFrame?.let { (frameT, image) -> if (frameT == t) return image }
        close()
        val image = generator.copyCGImageAtTime(CMTimeMakeWithSeconds(t, 600), actualTime = null, error = null)
            ?: return null
        lastFrame = t to image
        return image
    }

    /** to release */
    private fun crop(t: Double, box: Box): CGImageRef? {
        val frame = frame(t) ?: return null
        val width = CGImageGetWidth(frame).toDouble()
        val height = CGImageGetHeight(frame).toDouble()
        return CGImageCreateWithImageInRect(
            frame, CGRectMake(box.x * width, box.y * height, box.w * width, box.h * height),
        )
    }

    private fun whiteShare(image: CGImageRef, threshold: Int = 215): Double {
        val width = CGImageGetWidth(image)
        val height = CGImageGetHeight(image)
        val colorSpace = CGColorSpaceCreateDeviceRGB()
        val context = CGBitmapContextCreate(
            data = null, width = width, height = height, bitsPerComponent = 8u, bytesPerRow = width * 4u,
            space = colorSpace, bitmapInfo = CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value,
        )
        try {
            CGContextDrawImage(context, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), image)
            val pixels: CPointer<UByteVar> = CGBitmapContextGetData(context)?.reinterpret() ?: return 0.0
            val count = (width * height).toInt()
            var white = 0
            for (i in 0 until count) {
                if (pixels[4 * i].toInt() >= threshold && pixels[4 * i + 1].toInt() >= threshold &&
                    pixels[4 * i + 2].toInt() >= threshold
                ) white++
            }
            return white.toDouble() / count
        } finally {
            CGContextRelease(context)
            CGColorSpaceRelease(colorSpace)
        }
    }

    private fun png(image: CGImageRef): ByteArray? {
        val data = CFDataCreateMutable(null, 0) ?: return null
        val type = CFStringCreateWithCString(null, "public.png", kCFStringEncodingUTF8)
        try {
            val destination = CGImageDestinationCreateWithData(data, type, 1u, null) ?: return null
            try {
                CGImageDestinationAddImage(destination, image, null)
                if (!CGImageDestinationFinalize(destination)) return null
            } finally {
                CFRelease(destination)
            }
            val bytes = CFDataGetBytePtr(data) ?: return null
            return bytes.readBytes(CFDataGetLength(data).toInt())
        } finally {
            CFRelease(type)
            CFRelease(data)
        }
    }

    private companion object {
        const val READ_RETRIES = 3
    }
}
