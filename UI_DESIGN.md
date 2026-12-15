# MoneyTask — UI & Design System Specification (`UI_DESIGN.md`)

## 1. Visual Direction & Design Philosophy
- **Tone:** Calm, modern, financially trustworthy, productivity-focused.
- **Clutter Control:** Quiet neutral surfaces, disciplined typography, `4dp`/`8dp` spacing grid, restrained fade transitions (`120ms`–`150ms`), hairline-bordered cards, no neon glows or excessive gradients, consistent Material vector iconography (`Icons.Outlined` / `Icons.AutoMirrored`).
- **Theme Behavior:** Full Light, Dark, and System themes (`ThemeMode.SYSTEM`, `ThemeMode.LIGHT`, `ThemeMode.DARK`), with `dynamicColor = false` by default so MoneyTask maintains a consistent emerald-and-slate financial identity across Android devices.

---

## 2. Implemented Design Tokens (`com.moneytask.app.ui.theme`)

### 2.1 Color Palette (`Color.kt`)
- **Light Scheme:**
  - Primary: `#0B6E4F` (`onPrimary: #FFFFFF`, `primaryContainer: #CBEFE0`, `onPrimaryContainer: #042E1F`)
  - Secondary: `#3A6156` (`secondaryContainer: #D9EAE4`)
  - Tertiary: `#3E5F8A` (`tertiaryContainer: #D9E6F7`)
  - Background / Surface: `#F7F9F8` / `#FFFFFF` (`surfaceContainerLow: #F1F5F3`, `surfaceContainer: #EAEFEA`, `outlineVariant: #D5DFDA`, `onSurface: #111C17`, `onSurfaceVariant: #4C5D55`)
- **Dark Scheme:**
  - Primary: `#5AD3A3` (`onPrimary: #003825`, `primaryContainer: #08523A`, `onPrimaryContainer: #B7F3D9`)
  - Secondary: `#A2C9BC` (`secondaryContainer: #234B40`)
  - Tertiary: `#A4C4EC` (`tertiaryContainer: #28466B`)
  - Background / Surface: `#0D1210` / `#131A17` (`surfaceContainerLow: #161F1B`, `surfaceContainer: #1B2521`, `outlineVariant: #2B3832`, `onSurface: #E6EFEA`, `onSurfaceVariant: #9EB0A7`)
- **Semantic Financial Colors (`MoneyTaskSemanticColors`):**
  - `income`: Light `#0E7A4E` / Dark `#63DCAA`
  - `expense`: Light `#B53B2F` / Dark `#F28E82`
  - `transfer`: Light `#2B5B8C` / Dark `#8AB8E8`
  - `warning` (partial/sample notice): Light `#9A5B00` / Dark `#F2BC6B`
  - `completedNeutral`: Light `#42544C` / Dark `#9EB0A7`

### 2.2 Typography Scale (`Type.kt`)
- `displaySmall` (`32sp`, `SemiBold`, `tnum`) — Hero balance (`MoneyAmountTextStyles.heroBalance`)
- `headlineSmall` (`22sp`, `SemiBold`) — Top app bar screen titles
- `titleLarge` (`18sp`, `SemiBold`, `tnum` metric variant) — Summary metric figures
- `titleMedium` (`16sp`, `Medium`) / `titleSmall` (`14sp`, `Medium`) — Section headers & list titles
- `bodyLarge` (`15sp`) / `bodyMedium` (`14sp`) / `bodySmall` (`12sp`)
- `labelLarge` (`13sp`) / `labelMedium` (`12sp`) / `labelSmall` (`11sp`)
- All INR amounts render with `fontFeatureSettings = "tnum"` via `InrFormatter`.

### 2.3 Spacing, Shapes & Elevation (`Spacing.kt`, `Shape.kt`, `Elevation.kt`)
- **Spacing (`MoneyTaskSpacing`):** `xxs = 2dp`, `xs = 4dp`, `sm = 8dp`, `md = 12dp`, `lg = 16dp`, `xl = 20dp`, `xxl = 24dp`, `xxxl = 32dp`, `screenHorizontal = 16dp`, `cardPadding = 16dp`, `sectionGap = 20dp`, `minTouchTarget = 48dp`.
- **Shapes (`MoneyTaskShapes`):** `extraSmall = 6dp`, `small = 10dp`, `medium = 16dp`, `large = 20dp`, `extraLarge = 28dp`.
- **Elevation (`MoneyTaskElevation`):** Cards use `0dp` shadow + `1dp` `outlineVariant` hairline border; floating navigation bar uses `2dp` tonal elevation; sheets use `3dp`.

### 2.4 Component States & Accessibility
- All 4 core shells support deterministic preview modes (`Empty`, `Sample`, `Loading`, `Error`), with `Empty` as the honest default and `Sample` clearly badged `"Sample layout preview only — not saved financial records"`.
- Disabled controls (e.g., Activity search bar prior to Phase 5) use `enabled = false` and descriptive semantics.
- Minimum `48dp` interactive targets (`Modifier.heightIn(min = 48.dp)`), semantic `heading()` roles on titles/headers, explicit `contentDescription` on icon buttons, FAB, bottom tabs, charts, and masked balances (`₹ ••••••`).

---

## 3. Navigation & Screen Inventory (Updated through Phase 6)
- **Bottom Navigation (`MoneyTaskBottomBar`):** `Home`, `Tasks`, `Activity`, `Insights`, `More` (`launchSingleTop = true`, `restoreState = true`, `popUpTo(startDestination) { saveState = true }`).
- **Top-Bar Primary Quick-Add (`PrimaryTopBarAddButton`):** Placed directly in `MoneyTaskTopBar` on top-level tabs, `AccountsScreen`, and `CategoriesScreen` (replacing the bottom-right overlay FAB to resolve `T-304` list/row overlap). Opens `QuickAddSheet` routing `Add Expense`, `Add Income`, `Transfer Between Accounts`, and `New Money Task`.
- **Live Phase 5–6 Screens & Components:**
  1. `HomeScreen` + `HomeViewModel` (ledger-derived Net Worth across active accounts, eye mask toggle, explicitly labeled current-month Income/Expense totals excluding transfers & opening balances, real `Obligations & Tasks` summary card showing overdue/upcoming unpaid totals and due items while excluding goal allocations, quick action chips, live active accounts list, recent 5 ledger entries, storage status card).
  2. `TasksScreen` + `TasksViewModel` + `TaskPaymentSheet` (live Room-backed `Pending`, `Overdue`, `Today`, `Upcoming`, `Completed`, `All`, `Archived` filters; search; API 33+ notification permission banner with settings/grant actions and graceful denial fallback; visually distinct `Completed` workflow status vs `Unpaid`/`Partially paid`/`Paid`/`No payment` badges; expandable `TaskDetailSheet` showing expected/paid/remaining breakdown, linked payment transaction audit history + Void Payment confirmation, Edit, Complete/Reopen, Cancel, Archive/Unarchive; `RecurringRulesSheet` with pause/resume, delete keeping history, and idempotent `Check Due Now`).
  3. `TaskEditorScreen` + `TaskEditorViewModel` (title, notes, `TaskType` selector, `Expected amount (₹)` validated via `PaiseParser`, default expense category, `Today`/`Tomorrow`/`+7 days`/`DatePickerDialog` due date, priority, `ReminderOffset` WorkManager schedule selector with honest deferability copy, recurring `Daily`/`Weekly`/`Monthly`/`Yearly` + interval + optional end date).
  4. `ActivityScreen` + `ActivityViewModel` (live Room ledger grouped by date, search by note/UPI ref, type chips, filter bottom sheet w/ clickable `Include voided entries` row, detail sheet w/ `Edit` & `Void`, linked-task edit guard).
  5. `TransactionEditorScreen` + `TransactionEditorViewModel` + `NumericAmountKeypad`.
  6. `AccountsScreen`, `AccountDetailScreen`, `CategoriesScreen`.
  7. `MoreScreen` + `MorePreferencesViewModel` (Theme mode + live `Task Reminders & Privacy` DataStore switches: `Bill & obligation reminders`, `Overdue alerts`, `Hide amounts in notifications`; routes `Accounts` & `Categories` live, with `Budgets`..`About` pending Phases 7–11).
- **Phase 3 Shells Remaining:**
  8. `InsightsScreen` + `InsightsViewModel` (Phase 7).

---

## 4. Launcher Icon & Notification Icon Resources
- Adaptive icon resources (`mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml`) pairing vector emerald gradient `drawable-v24/ic_launcher_background.xml` with safe-zone-padded `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_foreground.png` and `<monochrome>` `drawable/ic_launcher_monochrome.xml`, plus legacy `ic_launcher.png`/`ic_launcher_round.png` and monochrome notification silhouette `drawable/ic_notification_moneytask.xml`.
