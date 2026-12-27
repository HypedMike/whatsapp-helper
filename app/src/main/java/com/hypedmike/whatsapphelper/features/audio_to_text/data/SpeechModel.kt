package com.hypedmike.whatsapphelper.features.audio_to_text.data

class ModelFile(val name: String, val size: Long, val sha256: String)

/** What a model consists of, which depends on its type. */
sealed interface ModelSource {
    /** Where the files are. Includes the exact version, so they never change. */
    val baseUrl: String
    val files: List<ModelFile>

    /** Knows one language ([language] is its ISO 639 code). Made by Kroko, CC BY-SA. */
    class Kroko(
        override val baseUrl: String,
        val language: String,
        val encoder: ModelFile,
        val decoder: ModelFile,
        val joiner: ModelFile,
        val tokens: ModelFile
    ) : ModelSource {
        override val files = listOf(encoder, decoder, joiner, tokens)
    }

    /** Knows many languages, and finds out by itself which one is spoken. Made by OpenAI, MIT. */
    class Whisper(
        override val baseUrl: String,
        val encoder: ModelFile,
        val decoder: ModelFile,
        val tokens: ModelFile
    ) : ModelSource {
        override val files = listOf(encoder, decoder, tokens)
    }
}

/**
 * The speech recognition models that can be used. The names are saved on the phone, as the user's
 * choice and as directories, so don't change them.
 */
enum class SpeechModel(internal val source: ModelSource) {
    ENGLISH(
        kroko(
            language = "en",
            version = "024e1460c1b379ec9c08b31c4a20178ff25e6047",
            encoderSha256 = "d9e1fc347fe75eb0656c89bbccedaf18c0520835334154b8fb389757edd91788",
            decoder = ModelFile(
                name = "decoder.onnx",
                size = 617_489,
                sha256 = "6ab9ff12eaea3c759c2cda414320dcd0e263eaf71b9cff6eca9f814544907708"
            ),
            joinerSha256 = "1ae2e9cf4e80fd57a26023c3d6f74a6e26bf3e799061b6b8e7c3ca961851bbba",
            tokens = ModelFile(
                name = "tokens.txt",
                size = 6_222,
                sha256 = "457687fd2ec323c2f47edf788db8b28e549d07a02058f4e268e259adeb9b4fd1"
            )
        )
    ),
    ITALIAN(
        kroko(
            language = "it",
            version = "e748910dbe2c46e7ec225ce3fe6b150ce1f66ba7",
            encoderSha256 = "81c436e4f1cc381276859c858e3e881e382d0e0ca77a21bea1fde74c1275f6b2",
            decoder = ModelFile(
                name = "decoder.onnx",
                size = 617_488,
                sha256 = "f9c8093a12cb93b14e82f9205f1c4f57cb19143e0cca0079c6770c717611961c"
            ),
            joinerSha256 = "3056ae55986ba4fb6203599baaeebb5f7eeb776798c3146df3bf76a198d172a9",
            tokens = ModelFile(
                name = "tokens.txt",
                size = 6_111,
                sha256 = "6a6978f5b7c11e5e21102fae7e41b2eb4d4ae2f980f75029804f7083935e0acd"
            )
        )
    ),
    TINY(
        whisper(
            name = "tiny",
            version = "65176e2deb88badc814a94058666cadccc29b61c",
            encoder = ModelFile(
                name = "tiny-encoder.int8.onnx",
                size = 12_937_772,
                sha256 = "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434"
            ),
            decoder = ModelFile(
                name = "tiny-decoder.int8.onnx",
                size = 89_855_401,
                sha256 = "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925"
            )
        )
    ),
    BASE(
        whisper(
            name = "base",
            version = "bb53ee204431c90d314c1cc08d28d23e5b7927cc",
            encoder = ModelFile(
                name = "base-encoder.int8.onnx",
                size = 29_120_534,
                sha256 = "0b8fb1304b6109976038efff5ace81720e00386f3ff6b54ee8c75291ca0a1e11"
            ),
            decoder = ModelFile(
                name = "base-decoder.int8.onnx",
                size = 130_672_026,
                sha256 = "9759d217388a01b3a4c7c15533201067b48ae819c4daafc8624e64b9409dc02d"
            )
        )
    ),
    SMALL(
        whisper(
            name = "small",
            version = "8f3c18b358db4d1f2fc1eae49d75cd20989e4309",
            encoder = ModelFile(
                name = "small-encoder.int8.onnx",
                size = 112_442_483,
                sha256 = "4cbe7b22fa9026b843b60a68640c747de05bafb1a11b57edc0e66c232d9f33a9"
            ),
            decoder = ModelFile(
                name = "small-decoder.int8.onnx",
                size = 262_226_114,
                sha256 = "acad50b5c782696e91b55914cc5ab4f756f1532f76e22aa6fc615f39fb69a8ee"
            )
        )
    );

    /** The ISO 639 code of the only language it knows, or null if it knows many. */
    val language: String? get() = (source as? ModelSource.Kroko)?.language
    val files: List<ModelFile> get() = source.files
    val size: Long get() = files.sumOf { it.size }
}

private fun kroko(
    language: String,
    version: String,
    encoderSha256: String,
    decoder: ModelFile,
    joinerSha256: String,
    tokens: ModelFile
) = ModelSource.Kroko(
    // The same files as in Banafo/Kroko-ASR, where they are packed into one that can't be used.
    baseUrl = "https://huggingface.co/kouhxp/sherpa-onnx-streaming-zipformer-$language-kroko" +
        "/resolve/$version",
    language = language,
    encoder = ModelFile(name = "encoder.onnx", size = 154_878_660, sha256 = encoderSha256),
    decoder = decoder,
    joiner = ModelFile(name = "joiner.onnx", size = 336_817, sha256 = joinerSha256),
    tokens = tokens
)

private fun whisper(name: String, version: String, encoder: ModelFile, decoder: ModelFile) =
    ModelSource.Whisper(
        baseUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-$name/resolve/$version",
        encoder = encoder,
        decoder = decoder,
        tokens = ModelFile(
            name = "$name-tokens.txt",
            size = 816_730,
            sha256 = "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"
        )
    )
