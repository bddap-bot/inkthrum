# Rendering investigation

## Unvalidated aggregate CPU attempt

**Q09 is CUT: frame cost remains unmeasured by an accepted method.** The calibration harness recorded failure; the numerical 20% comparison cannot override that failed result. No new timing run was made.

Five interleaved app/stock pairs and five letter gestures ran on one API 30 phone-profile boot (720×1280, 320 dpi, two CPUs, SwiftShader OpenGL, Vulkan off). The same installed catalog and application APK were used throughout. Each run resets `dumpsys gfxinfo`, reads the first `/proc/<pid>/task/<tid>/schedstat` field for the UI and RenderThread before and after the gesture, and divides runtime nanoseconds by the resulting total frame count. Pooled means divide summed CPU by summed frames; these are not frame percentiles. No local build overlapped measurement.

The one-shot known-work probe requested 100 draws burning 8 ms of UI CPU each. gfxinfo counted exactly 100 frames; measured UI CPU was **9.1502 ms/frame**, **14.38%** above target, within the required 20%. Actual burn was 8.2963 ms/frame, so measured overhead was 10.29%. A supplementary predeclared 1% burn-overshoot guard failed at 3.70%; the original failed guard record is retained. An earlier assessment accepted that numerical comparison despite the failed harness; that acceptance is withdrawn. The failed harness record controls Q09. Loaded-draw and counted-frame totals were both 100.

| Pair | App UI | App render | App total | Stock UI | Stock render | Stock total |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 1.396 | 8.985 | 10.382 | 3.245 | 27.654 | 30.899 |
| 2 | 1.143 | 6.689 | 7.832 | 2.690 | 15.563 | 18.253 |
| 3 | 1.370 | 7.496 | 8.866 | 2.544 | 16.558 | 19.102 |
| 4 | 1.588 | 13.083 | 14.672 | 2.728 | 17.811 | 20.538 |
| 5 | 1.785 | 9.087 | 10.872 | 2.592 | 10.461 | 13.053 |

All values below are unvalidated arithmetic means in ms/frame, retained for diagnosis rather than acceptance. The order was app/stock, stock/app, app/stock, stock/app, app/stock. Each scroll uses the same 99-point path and 98 × 40 ms requested delays; actual delivery lasted 4.135–4.503 seconds. One second of rendering settlement is included before the final counters.

| Operation | Frames | UI ms/frame | Render ms/frame | Total ms/frame |
| --- | ---: | ---: | ---: | ---: |
| App list | 473 | 1.448 | 8.975 | 10.423 |
| Stock list | 433 | 2.737 | 17.092 | 19.829 |
| Letter drawing | 153 | 1.804 | 17.990 | 19.794 |

The app-list pooled total **10.423 ms/frame** is below the stock mean **19.829** and its run range **13.053–30.899**. Drawing pooled UI CPU is **1.804 ms/frame**, below 8 ms. These raw inequalities do not pass Q09 because calibration failed. Each drawing is the same 33-point L with 32 × 40 ms requested delays; actual delivery lasted 1.318–1.441 seconds. Individual drawing UI means were 2.714, 1.822, 1.655, 1.563, 1.546 ms/frame.

[Raw counters, frames, gesture timestamps, APK hashes, catalog, probe source and capture procedure](validation/frame-cpu-means-api30.json) preserve the complete calculation. External host load was uncontrolled. This does not establish real-phone timing or a smooth 60 Hz experience. Historical software-renderer wall-clock percentiles below remain non-comparable for this CPU gate.

## Historical wall-clock investigation

Q09 was still open during this earlier investigation. Caching already-badged icons as bounded native-size bitmaps,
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
Q09 is now a named cut because its calibration harness failed; neither the aggregate attempt nor these older profiles establish accepted frame cost.

## CPU-accounting probe after the redesign

At that stage Q09 remained open. An API30 phone probe used the clean development APK
`bc97a2d0d40246dfca372109447ca9cafb9040a4e5e9f40c026d77ea6490ce97`,
720×1280 at 320 dpi, SwiftShader, and a four-second kernel-injected drawer gesture.
The proposed parser combined `sched_stat_runtime` CPU deltas with scheduler
and Choreographer timestamps. It rejected the trace: one UI-thread accounting
delta was 671,010 ns although successive task-runtime events were only
7,000 ns apart. Another exceeded its timestamp interval by about 502 μs.
The assumed per-frame accounting bounds therefore do not hold.

No median/p95 acceptance numbers are reported from that invalid parser. The
required five interleaved app/actual-stock-launcher pairs had not yet been completed. The newer aggregate table above supersedes this status.
A replacement must validate task-clock attribution and frame boundaries before
comparing results. Earlier wall-clock tables were measured on a software renderer
and are not comparable acceptance measurements. Real-phone timing remains unmeasured.
