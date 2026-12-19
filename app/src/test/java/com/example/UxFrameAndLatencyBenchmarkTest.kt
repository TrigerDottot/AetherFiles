package com.example

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.db.TagEntity
import com.example.data.prefs.SwipeGestureAction
import com.example.ui.components.ContentSurfaceCard
import com.example.ui.components.FileGridTile
import com.example.ui.components.FileRowCard
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.categoryVisual
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.AetherFilesTheme
import com.example.ui.theme.staggeredEntrance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class UxFrameAndLatencyBenchmarkTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun buildSampleFiles(count: Int): List<FileWithTags> {
        val categories = arrayOf("DOCUMENTS", "IMAGES", "VIDEO", "AUDIO", "ARCHIVES", "CODE", "VAULT", "OTHER")
        val mimes = arrayOf(
            "application/pdf",
            "text/plain",
            "application/zip",
            "text/markdown",
            "application/json",
            "application/octet-stream"
        )
        val tags = listOf(
            TagEntity(id = 1L, name = "Work", colorHex = 0xFF38BDF8),
            TagEntity(id = 2L, name = "Archive", colorHex = 0xFF34D399)
        )
        val baseTime = System.currentTimeMillis() - 10L * 86_400_000L
        return List(count) { idx ->
            val cat = categories[idx % categories.size]
            val mime = mimes[idx % mimes.size]
            FileWithTags(
                file = IndexedFileEntity(
                    uriString = "file:///storage/emulated/0/Documents/item_$idx.bin",
                    displayName = "Project_Asset_${idx}_Report.pdf",
                    parentPath = "Documents/Sprint_${idx % 6}",
                    sourceType = "DEVICE_STORAGE",
                    sourceId = "internal",
                    mimeType = mime,
                    category = cat,
                    sizeBytes = (idx + 1) * 18_432L,
                    lastModified = baseTime - (idx % 20) * 86_400_000L,
                    lastAccessedAt = baseTime - (idx % 5) * 3_600_000L,
                    sha256Hash = "hash_$idx",
                    isEncrypted = cat == "VAULT",
                    isStarred = idx % 3 == 0,
                    isHiddenOrTemp = false
                ),
                tags = if (idx % 2 == 0) tags else listOf(tags.first())
            )
        }
    }

    @Test
    fun bench_formatTimestamp_50k() {
        val base = System.currentTimeMillis() - 30L * 86_400_000L
        val samples = LongArray(20) { i -> base - i * 86_400_000L }
        // Warmup
        repeat(1_000) { formatTimestamp(samples[it % samples.size]) }

        var sinkLen = 0
        val startNs = System.nanoTime()
        repeat(50_000) { i ->
            sinkLen += formatTimestamp(samples[i % samples.size]).length
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        println("UX_BENCH | formatTimestamp (50,000 calls, >24h dates) | ${"%.2f".format(elapsedMs)} ms | sink=$sinkLen")
        assertTrue(sinkLen > 0)
    }

    @Test
    fun bench_categoryVisual_200k() {
        val cats = arrayOf("DOCUMENTS", "IMAGES", "VIDEO", "AUDIO", "ARCHIVES", "CODE", "VAULT", "OTHER", "UNKNOWN_EXT")
        // Warmup
        repeat(2_000) { categoryVisual(cats[it % cats.size]) }

        var sink = 0
        val startNs = System.nanoTime()
        repeat(200_000) { i ->
            sink += categoryVisual(cats[i % cats.size]).first.name.length
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        println("UX_BENCH | categoryVisual (200,000 calls incl. unknown) | ${"%.2f".format(elapsedMs)} ms | sink=$sink")
        assertTrue(sink > 0)
    }

    @Test
    fun bench_bottomNav_tabSwitch_recompositions_and_frameTime() {
        var selectedIndex by mutableIntStateOf(0)
        val dockParentRecompositions = AtomicInteger(0)

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            AetherFilesTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 96.dp)) {
                    SideEffect { dockParentRecompositions.incrementAndGet() }
                    CrystalLiquidBottomNav(
                        tabs = TopTabs,
                        selectedIndex = selectedIndex,
                        onSelectTab = { tab ->
                            selectedIndex = TopTabs.indexOf(tab).coerceAtLeast(0)
                        }
                    )
                }
            }
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()

        // Switch tab 0 -> 4 and step through 24 animation frames (~400ms @ 60fps)
        val recompsBefore = dockParentRecompositions.get()
        val frameTimesMs = DoubleArray(24)
        composeTestRule.runOnIdle { selectedIndex = 4 }
        for (frame in 0 until 24) {
            val t0 = System.nanoTime()
            composeTestRule.mainClock.advanceTimeBy(16L)
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.waitForIdle()
            frameTimesMs[frame] = (System.nanoTime() - t0) / 1_000_000.0
        }
        val avgMs = frameTimesMs.average()
        val sorted = frameTimesMs.sortedArray()
        val p95Ms = sorted[((sorted.size * 0.95).toInt()).coerceIn(0, sorted.lastIndex)]
        val recompsDuring = dockParentRecompositions.get() - recompsBefore
        println(
            "UX_BENCH | BottomNav tab glide (24 frames) | avg=${"%.2f".format(avgMs)} ms | p95=${"%.2f".format(p95Ms)} ms | dockParentRecomps=$recompsDuring | target60=16.67ms"
        )
        assertEquals(4, selectedIndex)
    }

    @Test
    fun bench_fileRowList_render_and_scroll_frameBudget() {
        val items = buildSampleFiles(120)
        var listStateRef: androidx.compose.foundation.lazy.LazyListState? = null

        composeTestRule.mainClock.autoAdvance = false
        val initStartNs = System.nanoTime()
        composeTestRule.setContent {
            val listState = rememberLazyListState()
            listStateRef = listState
            AetherFilesTheme {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.size(width = 412.dp, height = 840.dp)
                ) {
                    itemsIndexed(
                        items = items,
                        key = { _, it -> it.file.uriString },
                        contentType = { _, _ -> "indexed_file" }
                    ) { idx, item ->
                        FileRowCard(
                            item = item,
                            isSelected = idx == 1,
                            isBatchMode = false,
                            rightAction = SwipeGestureAction.STAR,
                            leftAction = SwipeGestureAction.ENCRYPT_VAULT,
                            onTap = {},
                            onLongPress = {},
                            onStarToggle = {},
                            onRightGesture = {},
                            onLeftGesture = {},
                            modifier = if (idx < 12) Modifier.staggeredEntrance(idx) else Modifier
                        )
                    }
                }
            }
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        val initMs = (System.nanoTime() - initStartNs) / 1_000_000.0

        val frameTimesMs = DoubleArray(20)
        for (step in 0 until 20) {
            val targetIdx = (step * 4).coerceAtMost(items.lastIndex)
            val t0 = System.nanoTime()
            composeTestRule.runOnIdle {
                runBlocking {
                    listStateRef?.scrollToItem(targetIdx, 24)
                }
            }
            composeTestRule.mainClock.advanceTimeBy(16L)
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.waitForIdle()
            frameTimesMs[step] = (System.nanoTime() - t0) / 1_000_000.0
        }
        val avgMs = frameTimesMs.average()
        val sorted = frameTimesMs.sortedArray()
        val p95Ms = sorted[((sorted.size * 0.95).toInt()).coerceIn(0, sorted.lastIndex)]
        println(
            "UX_BENCH | FileRowCard LazyColumn (120 items, 20 scroll frames) | init=${"%.2f".format(initMs)} ms | avg=${"%.2f".format(avgMs)} ms | p95=${"%.2f".format(p95Ms)} ms"
        )
        assertTrue(initMs > 0.0)
    }

    @Test
    fun bench_fileRowList_smoothScroll_60fpsBudget() {
        val items = buildSampleFiles(120)
        var listStateRef: androidx.compose.foundation.lazy.LazyListState? = null

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            val listState = rememberLazyListState()
            listStateRef = listState
            AetherFilesTheme {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.size(width = 412.dp, height = 840.dp)
                ) {
                    itemsIndexed(
                        items = items,
                        key = { _, it -> it.file.uriString },
                        contentType = { _, _ -> "indexed_file" }
                    ) { idx, item ->
                        FileRowCard(
                            item = item,
                            isSelected = idx == 1,
                            isBatchMode = false,
                            rightAction = SwipeGestureAction.STAR,
                            leftAction = SwipeGestureAction.ENCRYPT_VAULT,
                            onTap = {},
                            onLongPress = {},
                            onStarToggle = {},
                            onRightGesture = {},
                            onLeftGesture = {},
                            modifier = if (idx < 6) Modifier.staggeredEntrance(idx) else Modifier
                        )
                    }
                }
            }
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        // Warmup 5 frames
        repeat(5) {
            composeTestRule.runOnIdle {
                listStateRef?.dispatchRawDelta(120f)
            }
            composeTestRule.mainClock.advanceTimeBy(16L)
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.waitForIdle()
        }

        val frameTimesMs = DoubleArray(30)
        for (step in 0 until 30) {
            val t0 = System.nanoTime()
            composeTestRule.runOnIdle {
                listStateRef?.dispatchRawDelta(120f)
            }
            composeTestRule.mainClock.advanceTimeBy(16L)
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.waitForIdle()
            frameTimesMs[step] = (System.nanoTime() - t0) / 1_000_000.0
        }
        val avgMs = frameTimesMs.average()
        val sorted = frameTimesMs.sortedArray()
        val p95Ms = sorted[((sorted.size * 0.95).toInt()).coerceIn(0, sorted.lastIndex)]
        val estFps = if (avgMs > 0.0) 1000.0 / avgMs else 0.0
        println(
            "UX_BENCH | FileRowCard smooth scroll (30 frames @ 120px/frame) | avg=${"%.2f".format(avgMs)} ms | p95=${"%.2f".format(p95Ms)} ms | estCpuFps=${"%.1f".format(estFps)} | target60=16.67ms target120=8.33ms"
        )
        assertTrue(avgMs > 0.0)
    }

    @Test
    fun bench_fileGrid_render_and_scroll_frameBudget() {
        val items = buildSampleFiles(60)
        var gridStateRef: androidx.compose.foundation.lazy.grid.LazyGridState? = null

        composeTestRule.mainClock.autoAdvance = false
        val initStartNs = System.nanoTime()
        composeTestRule.setContent {
            val gridState = rememberLazyGridState()
            gridStateRef = gridState
            AetherFilesTheme {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    modifier = Modifier.size(width = 412.dp, height = 840.dp)
                ) {
                    gridItems(
                        items = items,
                        key = { it.file.uriString },
                        contentType = { "grid_file" }
                    ) { item ->
                        FileGridTile(
                            item = item,
                            isSelected = false,
                            onTap = {},
                            onLongPress = {}
                        )
                    }
                }
            }
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        val initMs = (System.nanoTime() - initStartNs) / 1_000_000.0

        val frameTimesMs = DoubleArray(12)
        for (step in 0 until 12) {
            val targetIdx = (step * 4).coerceAtMost(items.lastIndex)
            val t0 = System.nanoTime()
            composeTestRule.runOnIdle {
                runBlocking {
                    gridStateRef?.scrollToItem(targetIdx, 12)
                }
            }
            composeTestRule.mainClock.advanceTimeBy(16L)
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.waitForIdle()
            frameTimesMs[step] = (System.nanoTime() - t0) / 1_000_000.0
        }
        val avgMs = frameTimesMs.average()
        val sorted = frameTimesMs.sortedArray()
        val p95Ms = sorted[((sorted.size * 0.95).toInt()).coerceIn(0, sorted.lastIndex)]
        println(
            "UX_BENCH | FileGridTile LazyVerticalGrid (60 items, 12 scroll frames) | init=${"%.2f".format(initMs)} ms | avg=${"%.2f".format(avgMs)} ms | p95=${"%.2f".format(p95Ms)} ms"
        )
        assertTrue(initMs > 0.0)
    }

    @Test
    fun bench_nonInteractive_cards_and_heroGlass_recompose() {
        var tick by mutableIntStateOf(0)
        var cardShape = RoundedCornerShape(20.dp)
        val recompositions = AtomicInteger(0)

        composeTestRule.mainClock.autoAdvance = false
        val initStartNs = System.nanoTime()
        composeTestRule.setContent {
            AetherFilesTheme {
                Column(
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HeroGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Hero $tick", modifier = Modifier.padding(8.dp))
                    }
                    repeat(24) { idx ->
                        ContentSurfaceCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = cardShape
                        ) {
                            SideEffect { recompositions.incrementAndGet() }
                            Text("Static Row $idx ($tick)", modifier = Modifier.padding(4.dp))
                        }
                    }
                }
            }
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        val initMs = (System.nanoTime() - initStartNs) / 1_000_000.0

        val frameTimesMs = DoubleArray(15)
        for (i in 0 until 15) {
            val t0 = System.nanoTime()
            composeTestRule.runOnIdle { tick++ }
            composeTestRule.mainClock.advanceTimeBy(16L)
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.waitForIdle()
            frameTimesMs[i] = (System.nanoTime() - t0) / 1_000_000.0
        }
        println(
            "UX_BENCH | 24 Static ContentSurfaceCards + 1 HeroGlassCard (15 updates) | init=${"%.2f".format(initMs)} ms | avg=${"%.2f".format(frameTimesMs.average())} ms | recomps=${recompositions.get()}"
        )
        assertTrue(tick == 15)
    }

    @Test
    fun bench_searchDebounce_latency() = runBlocking {
        // Measure updated search query debounce interval matching AetherViewModel (35ms vs 180ms baseline)
        val query = MutableStateFlow("")
        val t0 = System.nanoTime()
        query.value = "budget"
        val emitted = query
            .debounce { q -> if (q.isBlank()) 0L else 35L }
            .distinctUntilChanged()
            .first { it == "budget" }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
        println("UX_BENCH | search debounce latency (35ms optimized) | ${"%.2f".format(elapsedMs)} ms | emitted=$emitted")
        assertEquals("budget", emitted)
    }
}
