package com.simad.global_search

import com.simad.global_search.core.settings.FileAccessMode
import com.simad.global_search.data.calendar.CalendarIndexSnapshot
import com.simad.global_search.data.files.FileIndexScope
import com.simad.global_search.data.files.FileIndexSnapshot
import com.simad.global_search.data.files.IndexedFile
import com.simad.global_search.data.index.IndexIssue
import com.simad.global_search.data.preferences.CalendarIndexOptions
import org.junit.Assert.*
import org.junit.Test

class SearchIndexSnapshotTest {
    @Test
    fun contentsAreReadOnlyWithAnAccessibleEnabledSource() {
        fun resolve(
            enabled: Boolean,
            granted: Boolean,
            readContents: Boolean,
        ) = FileIndexScope.resolve(
            enabled = enabled,
            preferredMode = FileAccessMode.SHARED_STORAGE,
            sharedGranted = granted,
            roots = emptySet(),
            readContents = readContents,
        )

        assertFalse(resolve(enabled = true, granted = false, readContents = true).readContents)
        assertFalse(resolve(enabled = false, granted = true, readContents = true).readContents)
        assertFalse(resolve(enabled = true, granted = true, readContents = false).readContents)
        assertTrue(resolve(enabled = true, granted = true, readContents = true).readContents)
    }

    @Test
    fun revokingSharedAccessSwitchesToAllowedFoldersAndRejectsLatePublications() {
        val root = "content://test/documents"

        fun resolve(granted: Boolean) = FileIndexScope.resolve(
            enabled = true,
            preferredMode = FileAccessMode.SHARED_STORAGE,
            sharedGranted = granted,
            roots = setOf(root),
            readContents = true,
        )

        val shared = FileIndexSnapshot().start(resolve(granted = true))
        assertEquals(FileAccessMode.SHARED_STORAGE, shared.access.mode)
        assertTrue(shared.access.roots.isEmpty())
        val folders = shared.start(resolve(granted = false))
        assertEquals(FileAccessMode.FOLDERS, folders.access.mode)
        assertEquals(setOf(root), folders.access.roots)
        assertTrue(folders.loading)
        assertTrue(folders.access.readContents)
        assertNotEquals(shared.generation, folders.generation)
        assertSame(folders, folders.fromScan(shared.scan) { it.copy(batches = listOf(emptyList()), issue = IndexIssue.Unavailable) })
        assertFalse(folders.fromScan(folders.scan) { it.copy(loading = false) }.loading)
    }

    @Test
    fun repeatedRefreshKeepsAnActiveScanAndImmediatelyRestartsACompletedOne() {
        val scope = FileIndexScope(FileAccessMode.FOLDERS, setOf("content://test/documents"))
        val first = FileIndexSnapshot().start(scope)
        assertSame(first, first.start(scope))
        val completed = first.copy(loading = false, batches = listOf(emptyList()))
        val refreshed = completed.start(scope)
        assertTrue(refreshed.loading)
        assertEquals(completed.batches, refreshed.batches)
        assertEquals(first.generation, refreshed.generation)
        assertNotEquals(first.scan, refreshed.scan)
        assertSame(refreshed, refreshed.fromScan(first.scan) { it.copy(loading = false) })
        val contentsEnabled = refreshed.start(scope.copy(readContents = true))
        assertNotEquals(refreshed.generation, contentsEnabled.generation)
    }

    @Test
    fun returnsDuringOneScanCoalesceIntoExactlyOneFollowUp() {
        val scope = FileIndexScope(FileAccessMode.SHARED_STORAGE)
        val active = FileIndexSnapshot().start(scope)
        val pending = active.start(scope, queueIfBusy = true)
        assertSame(pending, pending.start(scope, queueIfBusy = true))
        assertEquals(active.scan, pending.scan)
        val entries = listOf(emptyList<IndexedFile>())
        val next = pending.finish(entries, IndexIssue.Limited)
        assertTrue(next.loading)
        assertEquals(active.scan + 1, next.scan)
        assertEquals(active.generation, next.generation)
        assertEquals(entries, next.batches)
        assertFalse(next.refreshPending)
        assertSame(next, next.fromScan(active.scan) { it.finish(emptyList(), null) })
        val done = next.finish(entries, IndexIssue.Limited)
        assertFalse(done.loading)
        assertEquals(next.scan, done.scan)
        assertEquals(IndexIssue.Limited, done.issue)
        val revoked = pending.start(FileIndexScope())
        assertFalse(revoked.loading)
        assertFalse(revoked.refreshPending)
        assertSame(revoked, revoked.fromScan(active.scan) { it.finish(entries, null) })
    }

    @Test
    fun changingFoldersDropsOldResultsAndLosingAccessStopsIndexing() {
        val scope = FileIndexScope(FileAccessMode.FOLDERS, setOf("first", "second"))
        val active = FileIndexSnapshot().start(scope).copy(batches = listOf(emptyList()))
        val reduced = active.start(scope.copy(roots = setOf("second")))
        assertTrue(reduced.loading)
        assertTrue(reduced.batches.isEmpty())
        assertNotEquals(active.generation, reduced.generation)
        val revoked = reduced.start(FileIndexScope())
        assertFalse(revoked.loading)
        assertSame(revoked, revoked.fromScan(reduced.scan) { it.copy(batches = active.batches) })
        assertFalse(FileIndexSnapshot(loading = true).start(FileIndexScope()).loading)
    }

    @Test
    fun changingCalendarsInvalidatesAnInFlightRangeUntilTheNewSelectionIsReady() {
        val options = CalendarIndexOptions(enabled = true, calendarIds = setOf(1L), calendarDays = 30, pastMinutes = 0)
        val old = CalendarIndexSnapshot().withScope(options, granted = true).copy(ready = true)
        val changed = old.withScope(options.copy(calendarIds = setOf(2L)), granted = true)
        assertFalse(changed.acceptsRangeFrom(old))
        assertFalse(changed.acceptsRangeFrom(changed))
        val current = changed.copy(ready = true, revision = changed.revision + 1)
        assertTrue(current.acceptsRangeFrom(current))
        assertFalse(current.acceptsRangeFrom(old))
        val revoked = current.withScope(requireNotNull(current.options), granted = false)
        assertFalse(revoked.acceptsRangeFrom(current))
        assertTrue(revoked.selected.isEmpty())
        assertNull(revoked.upcoming.issue)
    }
}
