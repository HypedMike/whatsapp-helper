package com.hypedmike.whatsapphelper.features.audio_to_text.data

class ModelFile(val name: String, val size: Long, val sha256: String)

/** The Whisper models that can be used. Bigger ones make fewer mistakes, but are slower. */
enum class WhisperModel(
    /** Where the files are. Includes the exact version, so they never change. */
    internal val baseUrl: String,
    internal val encoder: ModelFile,
    internal val decoder: ModelFile,
    internal val tokens: ModelFile
) {
    /** Around 375 MB. */
    SMALL(
        baseUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/" +
            "8f3c18b358db4d1f2fc1eae49d75cd20989e4309",
        encoder = ModelFile(
            name = "small-encoder.int8.onnx",
            size = 112_442_483,
            sha256 = "4cbe7b22fa9026b843b60a68640c747de05bafb1a11b57edc0e66c232d9f33a9"
        ),
        decoder = ModelFile(
            name = "small-decoder.int8.onnx",
            size = 262_226_114,
            sha256 = "acad50b5c782696e91b55914cc5ab4f756f1532f76e22aa6fc615f39fb69a8ee"
        ),
        tokens = ModelFile(
            name = "small-tokens.txt",
            size = 816_730,
            sha256 = "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"
        )
    ),

    /** Around 1 GB. Needs a phone with a lot of memory. */
    LARGE_V3_TURBO(
        baseUrl = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-turbo/resolve/" +
            "2ca6ff69fc878651b770880507669577ac41c2ff",
        encoder = ModelFile(
            name = "turbo-encoder.int8.onnx",
            size = 674_716_297,
            sha256 = "b02dcdf54f348741e93fe732b67d933c8dcb6735655f710640143081db38878b"
        ),
        decoder = ModelFile(
            name = "turbo-decoder.int8.onnx",
            size = 361_080_764,
            sha256 = "20accd02388482eb3a46bd615631adfdc85e1eb2c7db9ea3f02a40ffe6b81547"
        ),
        tokens = ModelFile(
            name = "turbo-tokens.txt",
            size = 816_730,
            sha256 = "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"
        )
    );

    val files: List<ModelFile> get() = listOf(encoder, decoder, tokens)
    val size: Long get() = files.sumOf { it.size }
}
