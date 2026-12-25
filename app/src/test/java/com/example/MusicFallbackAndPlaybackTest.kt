package com.example

import com.example.data.SeedCatalog
import com.example.ui.screens.filterMusicTracks
import com.example.ui.util.MusicPreviewPlayer
import com.example.ui.viewmodel.formatMusicLoadError
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MusicFallbackAndPlaybackTest {

    @Test
    fun fallbackMusicCatalogIsNeverEmptyAndAllRawPreviewsResolve() {
        val fallback = SeedCatalog.defaultFallbackMusicTracks
        assertTrue(fallback.size >= 5)
        assertEquals(fallback.size, fallback.map { it.id }.toSet().size)
        fallback.forEach { track ->
            assertTrue("Track ${track.id} must be active", track.active)
            assertTrue("Track ${track.id} must have title", track.title.isNotBlank())
            assertTrue("Track ${track.id} must have singer", track.singer.isNotBlank())
            assertTrue("Track ${track.id} must have positive duration", track.durationSec > 0L)
            assertNotNull("Track ${track.id} raw preview must resolve", MusicPreviewPlayer.resolveRawResId(track.audioUrl))
        }
    }

    @Test
    fun resolveRawResIdReturnsNullForUnknownOrRemoteUrls() {
        assertNull(MusicPreviewPlayer.resolveRawResId(""))
        assertNull(MusicPreviewPlayer.resolveRawResId("raw://nonexistent_song"))
        assertNull(MusicPreviewPlayer.resolveRawResId("https://example.com/audio.mp3"))
    }

    @Test
    fun filterMusicTracksFiltersBuiltInFallbackTracksByLanguageCategoryAndQuery() {
        val all = SeedCatalog.defaultFallbackMusicTracks
        assertEquals(1, filterMusicTracks(all, "", "as", "All").size)
        assertEquals(2, filterMusicTracks(all, "", "hi", "All").size)
        assertEquals(1, filterMusicTracks(all, "mumbai", "All", "Indie").size)
        assertEquals(all.size, filterMusicTracks(all, "", "All", "All").size)
    }

    @Test
    fun formatMusicLoadErrorPreservesRealFirestoreCodeAndMessage() {
        val fsErr = FirebaseFirestoreException(
            "Missing or insufficient permissions",
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
        )
        val formatted = formatMusicLoadError(fsErr)
        assertTrue(formatted.contains("PERMISSION_DENIED"))
        assertTrue(formatted.contains("Missing or insufficient permissions"))

        val generic = formatMusicLoadError(IllegalStateException("network dropped"))
        assertTrue(generic.contains("IllegalStateException"))
        assertTrue(generic.contains("network dropped"))
    }
}
