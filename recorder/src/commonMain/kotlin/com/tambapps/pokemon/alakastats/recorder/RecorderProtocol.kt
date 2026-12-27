package com.tambapps.pokemon.alakastats.recorder

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

/**
 * What the Mac app, on the JVM, and the program reading its videos (macosArm64Main) tell each other, one JSON by line:
 * the app writes a [RecorderRequest] on the program's standard input, which it then keeps open for as long as it wants
 * the answer, and the program writes [RecorderMessage]s on its standard output, ending with the battles or a failure
 */
object RecorderProtocol {
    private val json = Json {
        ignoreUnknownKeys = true
        // the duration of a file that isn't a video
        allowSpecialFloatingPointValues = true
    }

    fun encode(request: RecorderRequest) = json.encodeToString(request)
    fun decodeRequest(line: String) = json.decodeFromString<RecorderRequest>(line)
    fun encode(message: RecorderMessage) = json.encodeToString(message)
    fun decodeMessage(line: String) = json.decodeFromString<RecorderMessage>(line)
}

/**
 * @param sprites the file of the sprites, see [SpriteMatcher.templates]
 */
@Serializable
class RecorderRequest(
    val videoPath: String,
    val names: RecorderNames,
    @Serializable(Base64Serializer::class) val sprites: ByteArray,
)

/** What a [RecorderDex] is made of */
@Serializable
class RecorderNames(
    val species: List<RecorderDex.Named>,
    val items: List<RecorderDex.Named>,
    val abilities: List<RecorderDex.Named>,
    val moves: List<RecorderDex.Named>,
    val learnsets: Map<String, Set<String>> = emptyMap(),
    val speciesAbilities: Map<String, Set<String>> = emptyMap(),
    val megaStones: Map<String, String> = emptyMap(),
    val foreignSpecies: List<RecorderDex.Named> = emptyList(),
    val speciesTypes: Map<String, List<String>> = emptyMap(),
) {
    fun toDex() = RecorderDex(species, items, abilities, moves, learnsets, speciesAbilities, megaStones, foreignSpecies, speciesTypes)
}

@Serializable
sealed interface RecorderMessage {
    /** How far the reading is, in seconds into the video */
    @Serializable
    @SerialName("progress")
    class Progress(val seconds: Double, val durationSeconds: Double) : RecorderMessage

    @Serializable
    @SerialName("battles")
    class Battles(val battles: List<RecordedBattle>) : RecorderMessage

    @Serializable
    @SerialName("failure")
    class Failure(val message: String) : RecorderMessage
}

internal object Base64Serializer : KSerializer<ByteArray> {
    override val descriptor = PrimitiveSerialDescriptor("Base64", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: ByteArray) = encoder.encodeString(Base64.encode(value))
    override fun deserialize(decoder: Decoder) = Base64.decode(decoder.decodeString())
}
