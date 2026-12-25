package com.example

import com.example.ui.components.ProductStoryViewerLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductStoryViewerTest {

    @Test
    fun previousIndexClampsAtZeroWithoutLooping() {
        assertEquals(0, ProductStoryViewerLogic.previousIndex(0))
        assertEquals(0, ProductStoryViewerLogic.previousIndex(1))
        assertEquals(2, ProductStoryViewerLogic.previousIndex(3))
    }

    @Test
    fun nextIndexWithLoopWrapsFromLastElementToZero() {
        assertEquals(0, ProductStoryViewerLogic.nextIndexWithLoop(0, totalCount = 0))
        assertEquals(0, ProductStoryViewerLogic.nextIndexWithLoop(0, totalCount = 1))
        assertEquals(1, ProductStoryViewerLogic.nextIndexWithLoop(0, totalCount = 3))
        assertEquals(2, ProductStoryViewerLogic.nextIndexWithLoop(1, totalCount = 3))
        assertEquals(0, ProductStoryViewerLogic.nextIndexWithLoop(2, totalCount = 3))
    }

    @Test
    fun imageCountdownRespectsFiveSecondsAndPause() {
        assertEquals(5_000L, ProductStoryViewerLogic.IMAGE_DURATION_MS)
        assertEquals(0f, ProductStoryViewerLogic.imageProgress(0L), 0.001f)
        assertEquals(0.5f, ProductStoryViewerLogic.imageProgress(2_500L), 0.001f)
        assertEquals(1f, ProductStoryViewerLogic.imageProgress(5_000L), 0.001f)

        val paused = ProductStoryViewerLogic.advanceElapsedMs(
            elapsedMs = 1_500L,
            deltaMs = 1_000L,
            isPaused = true,
        )
        assertEquals(1_500L, paused)

        val resumed = ProductStoryViewerLogic.advanceElapsedMs(
            elapsedMs = paused,
            deltaMs = 3_500L,
            isPaused = false,
        )
        assertEquals(5_000L, resumed)
        assertTrue(ProductStoryViewerLogic.shouldAdvanceImage(resumed))
        assertFalse(ProductStoryViewerLogic.shouldAdvanceImage(4_999L))
    }

    @Test
    fun videoLoopsTwiceBeforeAdvancingAndLoopsForeverWhenSingleItem() {
        assertEquals(2, ProductStoryViewerLogic.VIDEO_LOOP_COUNT)

        // Multi-item gallery: restart after play #1, advance after play #2
        assertTrue(ProductStoryViewerLogic.shouldRestartVideoOnEnd(completedLoopsAfterEnd = 1, totalItems = 3))
        assertFalse(ProductStoryViewerLogic.shouldRestartVideoOnEnd(completedLoopsAfterEnd = 2, totalItems = 3))

        // Single-item gallery: always restart
        assertTrue(ProductStoryViewerLogic.shouldRestartVideoOnEnd(completedLoopsAfterEnd = 2, totalItems = 1))
        assertTrue(ProductStoryViewerLogic.shouldRestartVideoOnEnd(completedLoopsAfterEnd = 5, totalItems = 1))

        // Continuous progress bar across 2 loops
        assertEquals(0.25f, ProductStoryViewerLogic.videoTotalProgress(completedLoops = 0, singlePlayProgress = 0.5f), 0.001f)
        assertEquals(0.5f, ProductStoryViewerLogic.videoTotalProgress(completedLoops = 1, singlePlayProgress = 0f), 0.001f)
        assertEquals(0.75f, ProductStoryViewerLogic.videoTotalProgress(completedLoops = 1, singlePlayProgress = 0.5f), 0.001f)
        assertEquals(1f, ProductStoryViewerLogic.videoTotalProgress(completedLoops = 1, singlePlayProgress = 1.4f), 0.001f)
    }

    @Test
    fun segmentProgressReflectsActiveProgressAndClampsBounds() {
        assertEquals(1f, ProductStoryViewerLogic.segmentProgress(0, 1, 0.4f), 0.001f)
        assertEquals(0.4f, ProductStoryViewerLogic.segmentProgress(1, 1, 0.4f), 0.001f)
        assertEquals(0f, ProductStoryViewerLogic.segmentProgress(2, 1, 0.4f), 0.001f)

        assertEquals(0f, ProductStoryViewerLogic.segmentProgress(1, 1, -0.5f), 0.001f)
        assertEquals(1f, ProductStoryViewerLogic.segmentProgress(1, 1, 1.8f), 0.001f)
    }
}
