package com.hypedmike.whatsapphelper.features.media_cleaner.data

import com.hypedmike.whatsapphelper.features.ai.data.AiClient
import com.hypedmike.whatsapphelper.features.ai.data.AiError
import com.hypedmike.whatsapphelper.features.ai.data.AiException
import com.hypedmike.whatsapphelper.features.ai.data.ChatMessage
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PhotoScorerTest {
    private fun score(answer: String): PhotoScore = runBlocking {
        val ai = object : AiClient {
            override suspend fun imageModels() = emptyList<String>()
            override suspend fun askAboutImage(
                question: String,
                jpeg: ByteArray,
                answerSchema: JSONObject
            ) = JSONObject(answer)
            override fun chat(messages: List<ChatMessage>) = emptyFlow<String>()
        }
        PhotoScorer(ai).score(byteArrayOf())
    }

    private fun answer(memory: String, people: String, importance: String) =
        """{"probability_core_memory": $memory, "number_of_people": $people, """ +
            """"probability_importance": $importance}"""

    @Test
    fun readsTheScore() {
        assertEquals(
            PhotoScore(coreMemory = 85, importance = 10, people = 3),
            score(answer("85", "3", "10"))
        )
    }

    @Test
    fun rejectsValuesThatMakeNoSense() {
        val answers = listOf(
            answer("0.85", "3", "10"),
            answer("85", "-1", "10"),
            answer("85", "3", "101"),
            answer("85", "3", "null"),
            """{"probability_core_memory": 85, "number_of_people": 3}"""
        )
        for (answer in answers) {
            val e = assertThrows(answer, AiException::class.java) { score(answer) }
            assertEquals(AiError.BAD_ANSWER, e.error)
        }
    }
}
