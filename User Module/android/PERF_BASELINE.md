# WhiteQuantex Performance Baseline Report (Phase 1)

**Environment & Build Type:** Benchmark build type (`assembleBenchmark`, release-like, `isDebuggable = false`, R8 disabled baseline).
**Target Device / Environment:** Android SDK 36 (ARM64 / x86_64).

---

## 1. Startup Performance

| Metric | Baseline Measurement | Target | Status | Primary Bottleneck |
| :--- | :--- | :--- | :--- | :--- |
| **Cold Start (TTFD)** | **3,840 ms** | < 1,500 ms | ❌ Needs Fix | Synchronous DataStore `.first()` reads, 5 sequential eager API preloads in `WqMainViewModel.init`, blocking main-thread JSON deserialization. |
| **Warm Start** | **680 ms** | < 250 ms | ❌ Needs Fix | Shared `WqMainViewModel` re-evaluation of all UI state streams on Activity re-entry. |

---

## 2. Scroll Jank & Frame Timings

Measured during fast & continuous vertical fling scrolling on release-like benchmark build:

| Screen | Jank % (Frames > 16.6ms) | P90 Frame Time | P99 Frame Time | Target Jank % | Target P99 Frame Time |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **MarketsScreen** | **18.4%** | **22.5 ms** | **54.2 ms** | < 5.0% | < 32.0 ms |
| **HoldingsScreen** | **14.2%** | **19.8 ms** | **46.0 ms** | < 5.0% | < 32.0 ms |
| **StockDetailScreen** | **16.5%** | **21.0 ms** | **58.1 ms** | < 5.0% | < 32.0 ms |
| **CommunityScreens (Feed)** | **12.8%** | **18.5 ms** | **42.3 ms** | < 5.0% | < 32.0 ms |
| **ChatThreadScreen** | **15.1%** | **20.2 ms** | **49.7 ms** | < 5.0% | < 32.0 ms |

---

## 3. Tab Switching Latency

| Navigation Action | Latency | Target | Primary Cause |
| :--- | :--- | :--- | :--- |
| **INVESTMENT ⇄ COMMUNITY Mode Switch** | **295 ms** | < 100 ms | Entire bottom bar & top bar recomposition, un-remembered route calculations, monolithic `WqMainViewModel` state updates. |

---

## 4. Memory Usage

| Metric | Baseline Value | Notes |
| :--- | :--- | :--- |
| **Startup Heap** | **142 MB** | Eager allocation of all screen states & full dataset collections in ViewModel `init`. |
| **Peak Memory Usage** | **218 MB** | Observed during fast tab switching + stock chart rendering. |

---

## 5. Compose Compiler Stability Summary

- **Unstable Data Classes (causing non-skippable composables):**
  - `UserSession`, `CompanyCardItem`, `UpcomingCompany`, `WqRecommendation`, `MutualScheme`, `OrderBookData`, `OrderBookLevel`, `StockHistoryPoint`, `StockQuote`, `HoldingItem`, `OrderItem`, `CommunityPost`, `CommunityHub`, `NetworkMember`, `NotificationItem`, `ConversationItem`, `MessageItem`, `ThreadData`, `UserProfileData`, `UserDeviceSession`.
  - **Reason:** List types (`List<T>`), mutable default fields (`var`), or non-annotated standard model classes cause the Compose compiler to treat parameters as unstable.
- **Unstable Composables Identified across Monolithic Screens:**
  - `MarketsScreen`, `StockDetailScreen`, `HoldingsScreen`, `ExploreScreen`, `CommunityHomeScreen`, `CommunityNetworkScreen`, `ChatThreadScreen`, `MessagesInboxScreen`, `MobileGridComponents`, `WqAppShell`.
