# Android App Performance Optimization Guide (Kotlin)

To eliminate input lag, UI delays, and FPS drops in a Kotlin Android app, prioritize offloading work from the `Main` thread, optimizing UI rendering (Compose or Views), and profiling on a `release` build.

---

## 1. Measure Before Optimizing

* **Test on a `release` build with R8 enabled:** Debug builds disable compiler optimizations and add runtime overhead, which significantly lowers FPS. Always benchmark real-world smoothness with `isMinifyEnabled = true`.
* **Use the Android Studio Profiler (CPU, Memory, and Frame Timing):**
  * Inspect **jank** (frames exceeding **~16.6 ms** at 60 Hz or **~8.3 ms** at 120 Hz).
  * Identify long-running calls on the `main` thread (disk I/O, JSON parsing, database queries, or heavy loops).

---

## 2. UI Rendering & FPS (Jetpack Compose vs. XML Views)

### If using Jetpack Compose
* **Defer state reads and avoid unnecessary recompositions:**
  * Use `derivedStateOf` when a computed value changes less frequently than its input state (e.g., scroll thresholds).
  * Use `Modifier.graphicsLayer { ... }` for animations and transformations (`alpha`, `translationX/Y`, `scale`, `rotation`) so they run during the draw phase without triggering recomposition or relayout on every frame.
* **Optimize lists (`LazyColumn` / `LazyRow`):**
  * Always provide stable, unique `key` parameters in `items(...)`.
  * Keep item composables lightweight and avoid heavy allocations during scrolling.
* **Watch out for expensive visual effects:**
  * Heavy real-time blurs, layered shadows, or large semi-transparent overlays animated over scrolling content can quickly drop FPS on mid-range and entry-level GPUs.

### If using XML & `RecyclerView`
* Keep `onBindViewHolder` fast—avoid synchronous formatting, heavy object creation, or complex logic inside it.
* Use `ListAdapter` with `DiffUtil` instead of `notifyDataSetChanged()`.
* Flatten deep view hierarchies and avoid nested weights or overly complex `ConstraintLayout` chains.

---

## 3. Main Thread & Concurrency (Kotlin Coroutines)

* **Never block `Dispatchers.Main`:** Offload file I/O, network/database operations, and JSON serialization to `Dispatchers.IO`, and CPU-intensive work (sorting, filtering, image processing) to `Dispatchers.Default`.
* **Prevent coroutine flooding on rapid user input:** Cancel stale jobs or apply `debounce` / `distinctUntilChanged` in your `ViewModel` (`viewModelScope`) during fast typing, scrolling, or tab switching.

---

## 4. Images, Memory & Cold Start

* **Optimize image loading:** Use an image library with built-in memory and disk caching (such as **Coil** or **Glide**), downsample images to the exact target container size, and avoid decoding full-resolution bitmaps in lists.
* **Minimize Garbage Collection (GC) pauses:** Avoid allocating temporary objects inside tight loops, `onDraw`, or scroll callbacks.
* **Speed up cold start:** Defer non-critical SDK initializations and heavy setup until after the first frame is drawn, or initialize them lazily on demand.

---

## Quick Troubleshooting Matrix

| Symptom | Likely Cause | First Action |
| :--- | :--- | :--- |
| **Stuttering while scrolling or switching tabs** | Heavy recomposition/layout passes or unresized bitmaps | Isolate animations with `graphicsLayer`, add `key` to lists, downsample images |
| **Input delay when tapping or navigating** | Synchronous or heavy work running on `Dispatchers.Main` | Move I/O and CPU tasks to `IO`/`Default` dispatchers and profile a `release` build |
| **FPS drops during transitions or animations** | GPU-heavy effects (`blur`, alpha layers) over large moving areas | Simplify animated visual effects and verify performance in `release` mode |