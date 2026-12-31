package com.hypedmike.whatsapphelper.features.ai.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiSettingsTest {
    @Test
    fun completesAShortAddress() {
        assertEquals("http://192.168.1.10:11434", parseAiAddress(" 192.168.1.10 "))
        assertEquals("http://my-pc.local:11434", parseAiAddress("my-pc.local"))
        assertEquals("http://192.168.1.10:8080", parseAiAddress("192.168.1.10:8080"))
    }

    @Test
    fun keepsACompleteAddress() {
        assertEquals("http://192.168.1.10:11434", parseAiAddress("http://192.168.1.10:11434/"))
        assertEquals("https://ai.example.com/ollama", parseAiAddress("https://ai.example.com/ollama/"))
    }

    @Test
    fun rejectsWhatIsNotAnAddress() {
        listOf("", "http://", "two words", "ftp://192.168.1.10", "192.168.1.10?a=b").forEach {
            assertNull(it, parseAiAddress(it))
        }
    }
}
