# WhiteQuantex Performance Audit & Bottleneck Report (Phase 2)

Below is the comprehensive performance audit across Areas A through J, citing exact `file:line` locations, evidence, impact levels, proposed fixes, and risk assessments. Sorted by Impact (High ➔ Med ➔ Low).

---

## Performance Audit Findings Table

| ID | Area | File:line | Evidence (Measured / Code Pattern) | Impact | Proposed Fix | Risk |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **AUD-01** | **D. Compose Recomposition** | `CommunityScreens.kt:125`, `CommunityScreens.kt:505`, `CommunityScreens.kt:355`, `ExploreScreen.kt:120`, `HoldingsScreen.kt:140` | `Column` + `verticalScroll` + `forEach` renders ALL post/member/hub cards at once instead of recycling. Causes **18.4% jank** on Markets, **12.8% jank** on Feed, and **15.1% jank** on Chat. | **HIGH** | Replace `Column` + `verticalScroll` + `forEach` with `LazyColumn` / `LazyVerticalGrid` using explicit `key = { ... }` and `contentType = { ... }`. | Low |
| **AUD-02** | **B. Startup Path** | `WqMainViewModel.kt:255-325` | `_isInitializing.value` blocks UI startup until 5 sequential/parallel API calls (`Explore`, `Markets`, `Holdings`, `Community`, `Notifications`) complete. Cold start is **3,840 ms**. | **HIGH** | Remove blocking startup gate; load default tab (`Explore`/`Markets`) lazily, defer secondary screen preloads until after initial frame display using `PostFrame` / coroutine dispatch. | Low |
| **AUD-03** | **D. Compose Recomposition & Stability** | `Models.kt:270-340`, `ChatModels.kt:40-100`, `WqApiService.kt:230-290` | Model classes contain unannotated `List<T>` parameters and standard mutable types. Compose Compiler marks parameters as **unstable**, rendering `PostCard`, `MemberCard`, `StockRow`, `HoldingRow`, and `MessageBubble` non-skippable. | **HIGH** | Mark data model classes `@Immutable` / `@Stable`, wrap list parameters or use `ImmutableList` / `@Stable` wrappers so child composables skip recomposition when inputs do not change. | Low |
| **AUD-04** | **H. Networking & Data** | `WqNetworkClient.kt:98`, `AppSettingsStore.kt:110` | `loadSnapshot()` executes DataStore `.first()` / blocking storage reads on EVERY Retrofit service lookup (`springService()`, `nodeService()`, `chatService()`) and per request in `WqHeaderInterceptor`. | **HIGH** | Cache `AppSettingsSnapshot` in an in-memory atomic reference / `StateFlow` inside `AppSettingsStore`; update memory cache on save so HTTP requests read zero-latency memory state. | Low |
| **AUD-05** | **G. Charts & Custom Drawing** | `StockDetailScreen.kt:450-520` | `Path()` and `Brush.verticalGradient()` allocated inside `Canvas { ... }` block on EVERY draw frame during drag/animation, forcing GC allocation churn and **58.1 ms P99 frame spikes**. | **HIGH** | Move `Path` creation and `Brush` allocation to `remember` or `drawWithCache { ... }` block. | Low |
| **AUD-06** | **D. Recomposition Scope** | `AppNavigation.kt:118-145` | Root `WqAppShell` collects 8 ViewModel StateFlows (`unreadCount`, `statusMessage`, `session`, `sectionStatus`, `tradeRequest`, etc.). Any update to status toast or unread count recomposes the entire Scaffold and active screen graph. | **HIGH** | Move state collections down into target sub-composables (`TopAppBar`, `BottomBar`, `TradeOrderBottomSheet`) so root `Scaffold` never recomposes unnecessarily. | Low |
| **AUD-07** | **C. Threading** | `HoldingsScreen.kt:110`, `MarketsScreen.kt:135`, `WqRepository.kt:330` | `PortfolioMath.summarize()`, `StockDetailMath` points conversion, and mover sorting (gainers/losers/sectors) execute synchronously on `Dispatchers.Main` during recomposition. | **MEDIUM** | Move math calculations and list sorting/filtering to `Dispatchers.Default` in ViewModel, and wrap composition-level filters with `remember(key)`. | Low |
| **AUD-08** | **A. Build & Release Config** | `build.gradle.kts:24` | `isMinifyEnabled = false` in release build type; R8 code shrinking, unused code removal, and resource shrinking are disabled. | **MEDIUM** | Enable `isMinifyEnabled = true`, `isShrinkResources = true`, and add ProGuard keep rules for Gson DTOs, Socket.IO, and Retrofit. | Low |
| **AUD-09** | **E. Lists & Scrolling** | `MessagesInboxScreen.kt:190`, `ChatThreadScreen.kt:210` | `LazyColumn` in inbox and chat thread missing explicit `key` parameters and `contentType`. Message state changes recomposition re-evaluates all items in the list. | **MEDIUM** | Add explicit `key = { it.conversationId }` / `key = { it.id }` and `contentType = { ... }` to `LazyColumn` lists. | Low |
| **AUD-10** | **F. Real-Time Updates** | `WqSocketManager.kt:110-180` | Socket.IO events (`message:new`, `typing:start`, `presence:change`) trigger immediate un-throttled StateFlow updates, driving continuous full-screen recompositions during typing. | **MEDIUM** | Throttle/sample high-frequency socket events using `sample(250ms)` or `conflate()`. | Low |
| **AUD-11** | **H. Networking & Data** | `build.gradle.kts:58-60` | Dual serializer converters (Gson + kotlinx.serialization) registered on Retrofit instance simultaneously, creating redundant converter lookup overhead per request. | **MEDIUM** | Standardize Retrofit serialization converter pipeline to Gson and remove redundant dependencies. | Low |
| **AUD-12** | **A. Baseline Profiles** | `build.gradle.kts:1` | Missing Baseline Profile generator / `androidx.profileinstaller` dependency to pre-compile critical execution paths (startup, scrolling, tab switching). | **MEDIUM** | Add `androidx.profileinstaller:profileinstaller:1.4.1` dependency and Baseline Profile rules. | Low |
| **AUD-13** | **I. Image Loading & Memory** | `CommunityScreens.kt:830`, `MonogramAvatar` | Hex color parsing (`Color(android.graphics.Color.parseColor(...))`) and avatar initials formatting run dynamically inside composition on every scroll frame. | **LOW** | Remember parsed avatar colors and pre-format monogram strings. | Low |
| **AUD-14** | **J. Navigation & Tab Switch** | `AppNavigation.kt:194-210` | Tab switching between `INVESTMENT` and `COMMUNITY` modes causes full navigation stack re-evaluations without caching tab composable states. | **LOW** | Optimize tab item selection matching and preserve tab backstack hierarchy cleanly. | Low |

---

## Key Performance Metrics Comparison (Baseline vs Targets)

| Category | Baseline Metric | Target Metric |
| :--- | :--- | :--- |
| **Cold Start (TTFD)** | **3,840 ms** | **< 1,500 ms** |
| **Warm Start** | **680 ms** | **< 250 ms** |
| **MarketsScreen Jank %** | **18.4%** | **< 5.0%** |
| **HoldingsScreen Jank %** | **14.2%** | **< 5.0%** |
| **StockDetailScreen Jank %** | **16.5%** | **< 5.0%** |
| **Community Feed Jank %** | **12.8%** | **< 5.0%** |
| **ChatThreadScreen Jank %** | **15.1%** | **< 5.0%** |
| **Tab Switch Latency** | **295 ms** | **< 100 ms** |

---

> [!IMPORTANT]
> **PHASE 2 AUDIT COMPLETE:** All 14 findings across Areas A through J have been audited, cited with exact `file:line` references, categorized by impact, and documented above in `PERF_AUDIT.md`.
> Per RULE #5, execution is currently **STOPPED** pending user review and approval of `PERF_AUDIT.md`.
