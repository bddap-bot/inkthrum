# Rendering investigation

Q09 remains open. Caching already-badged icons as bounded native-size bitmaps,
caching the personal profile serial, and removing two redundant opaque
background fills did not bring scrolling or handwriting within the stock-list
reference. These changes reduce specific work in the rendering path; a causal
end-to-end speedup is not established by the measurements below.

The candidate passes [31 Home checks](validation/home-raster-api30-phone.json),
[14 appearance checks](validation/appearance-raster-api30-phone.json) and
[14 managed-profile checks](validation/profiles-raster-api30-phone.json).
The last suite verifies distinct badge pixels and exact personal/work launches.
A fresh image-only sanity review found the four phone states readable without
blank or clipped icons; it did not approve the unfinished overall design.

## Same-boot comparison

All runs used the same API 30 software-rendered boot: two virtual CPUs,
2,048 MiB effective guest RAM, 720×1280 at 320 dpi, SwiftShader OpenGL and
Vulkan disabled. The emulator raised the requested 1,536 MiB to 2,048 MiB.
No fitting or builds ran alongside the timed gestures. Unrelated host load
was uncontrolled. A reference before and after the candidate exposes the
substantial timing variation; the faster reference is the conservative gate.

| Flow | Frames | p50 / p95 / p99 ms | Over 16.67 ms | Flagged rows excluded |
| --- | ---: | --- | ---: | ---: |
| [Reference before](validation/frames-raster-reference.json) | 349 | 76.74 / 310.07 / 548.44 | 320 | 2 |
| [Drawer](validation/frames-raster-scroll.json) | 193 | 183.57 / 557.49 / 867.22 | 184 | 0 |
| [Draw and recognize L](validation/frames-raster-draw.json) | 400 | 85.78 / 481.50 / 642.33 | 346 | 6 |
| [Reference after](validation/frames-raster-reference-after.json) | 192 | 171.77 / 513.12 / 850.44 | 187 | 0 |

Scrolling fails at both p50 and p95 even against the slower reference. Drawing
fails against the faster reference. **Real-phone frame timing was not measured.**
The earlier host-GPU boot attempt remains recorded in the
[previous comparison](validation/frames-api30-comparison.json); it could not
create a usable GLES context.

Each reference uses a plain framework ListView with 40 text rows. A native
adapter probe verifies that the app drawer also contains exactly 40 entries;
the fixture excludes Inkthrum itself and requires a single personal profile.
The count probe and subsequent Activity restart happen before timing. Twelve
alternating 400 ms swipes use identical coordinates for the two lists. Ten
33-point L gestures include the first classifier invocation. The app retains
its normal icons and header; the reference has its normal full-screen viewport.

The reported metric is completed, Flags=0 `FrameCompleted − IntendedVsync`
wall time with nearest-rank percentiles. Each gesture resets the frame buffer;
raw traces, rejected-row counts and exact installed APK/test hashes are in the
linked records. There are no invalid or incomplete rows in these four runs.
The [comparison](validation/frames-raster-comparison.json) also retains baseline
summaries; [build identity](validation/frames-raster-build.json) binds the measured
candidate to source-file digests. These are emulator observations, not GPU
execution-time measurements or proof of a 60 Hz experience.

## Profile findings

The [two-gesture, one-millisecond Java method profiles](validation/frame-method-profiles.json)
used the pre-change APK `9e1bc7…`; the timing table uses candidate `bcad271…`.
Most sampled wall time accumulated inside rendering synchronization. For scrolling, `nSyncAndDrawFrame` accumulated 2,546.53 ms sampled wall
time but 21.01 ms thread CPU; row binding accumulated 105.35 ms wall / 31.42 ms
CPU. For drawing, the corresponding renderer totals were 5,332.41 / 164.98 ms.
These inclusive totals overlap and include the diagnostic's navigation and
settling. Sampled entries are not exact call or allocation counts.

Source inspection found a Binder-backed profile serial lookup per row binding,
adaptive icon paths scaled/drawn during rendering, and three opaque background
fills without wallpaper. The candidate caches the serial once per Activity,
rasterizes after profile badging into a 96-entry icon cache, and retains one
opaque window backing. Wallpaper still uses its rounded opaque content panel.
Icons are invalidated for catalog and appearance changes.

Drawing still allocates JSON point objects during input and sends the completed
batch to Rust. JNI runs on pointer transitions and batch completion, not every
point. During writing the list alpha is zero, not partially translucent. These observations do not yet identify the remaining rendering cost.
A validated CPU comparison is required before deciding whether further optimization is needed.

## CPU-accounting probe after the redesign

Q09 remains open. A fresh API30 phone probe used the clean development APK
`bc97a2d0d40246dfca372109447ca9cafb9040a4e5e9f40c026d77ea6490ce97`,
720×1280 at 320 dpi, SwiftShader, and a four-second kernel-injected drawer gesture.
The proposed parser combined `sched_stat_runtime` CPU deltas with scheduler
and Choreographer timestamps. It rejected the trace: one UI-thread accounting
delta was 671,010 ns although successive task-runtime events were only
7,000 ns apart. Another exceeded its timestamp interval by about 502 μs.
The assumed per-frame accounting bounds therefore do not hold.

No median/p95 acceptance numbers are reported from that invalid parser. The
required five interleaved app/actual-stock-launcher pairs have not been completed.
A replacement must validate task-clock attribution and frame boundaries before
comparing results. Earlier wall-clock tables were measured on a software renderer
and are not comparable acceptance measurements. Real-phone timing remains unmeasured.
