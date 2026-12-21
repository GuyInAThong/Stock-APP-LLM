package com.example.llmstock

import com.example.llmstock.util.resolveImageModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageModelTests {

    private val noFiles: (String) -> Boolean = { false }

    @Test
    fun prefersALocalFileWhenItIsOnDisk() {
        val result = resolveImageModel("/data/img.jpg", "https://cdn/img.jpg") { it == "/data/img.jpg" }
        assertEquals("/data/img.jpg", result)
    }

    @Test
    fun stripsTheFileSchemeBeforeCheckingDisk() {
        val result = resolveImageModel("file:///data/img.jpg", null) { it == "/data/img.jpg" }
        assertEquals("/data/img.jpg", result)
    }

    @Test
    fun fallsBackToTheOnlineUrlWhenSyncReplacedImageUrlWithAB2Key() {
        // This is the regression that left an empty frame after a sync.
        val result = resolveImageModel("b2://images/1.jpg", "https://cdn/img.jpg", noFiles)
        assertEquals("https://cdn/img.jpg", result)
    }

    @Test
    fun returnsNullWhenOnlyAB2KeyIsKnown() {
        assertNull(resolveImageModel("b2://images/1.jpg", null, noFiles))
    }

    @Test
    fun returnsNullWhenThereIsNothingToShow() {
        assertNull(resolveImageModel(null, null, noFiles))
        assertNull(resolveImageModel("", "   ", noFiles))
    }

    @Test
    fun ignoresALocalPathThatNoLongerExists() {
        // A deleted cached file must not be handed to the loader as if it were there.
        assertNull(resolveImageModel("/data/gone.jpg", null, noFiles))
    }

    @Test
    fun keepsAPlainRemoteUrl() {
        assertEquals("https://cdn/a.png", resolveImageModel("https://cdn/a.png", null, noFiles))
        assertEquals("http://cdn/a.png", resolveImageModel("http://cdn/a.png", null, noFiles))
    }
}
