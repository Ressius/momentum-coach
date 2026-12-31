# Design System: Momentum — Personal Adaptive Fitness Coach (Pixel 10)
**Project ID:** `com.momentum.coach` (Android 16 / Jetpack Compose / Material 3)

## 1. Visual Theme & Atmosphere
Momentum embraces a **Calm Executive Dark Performance** atmosphere tuned specifically for the Pixel 10 OLED display. Rather than loud neon fitness dashboards or generic template cards, the interface uses a deep midnight obsidian canvas to let real biometric signals breathe: weight trajectory, recovery readiness, and today's single clear workout action.

Every screen follows the `gemini-frontend-design` restraint principles:
- **Direct entry into live utility**: No marketing hero banners, no fake telemetry ("LIVE" dots), no decorative non-interactive chips or badges, and no bordered cards nested inside other bordered cards.
- **Calm, glanceable hierarchy**: Primary metrics and actions are readable in under 3 seconds, whether outdoors in sunlight, at the gym between sets, or at home in the evening.
- **Honest, encouraging copy**: Natural Quebec French, sentence-case UI labels (never tracked-out `ALL CAPS` kickers), and no filler words.

## 2. Color Palette & Roles
All foreground text colors are verified against WCAG AA (`>= 4.5:1`) on `#0B1020` and `#131B30`:

- **Midnight Obsidian (`#0B1020`)**: Primary OLED app background and Android 16 Splash Screen canvas; maximizes battery efficiency and visual focus.
- **Deep Slate Navy (`#131B30`)**: Primary elevated surface for main content cards (`MomentumCard`) and the bottom navigation bar.
- **Indigo Mist Surface (`#1B2540`)**: Secondary surface tint for inline metric strips, progress tracks, and incoming Coach Gemini chat bubbles (used without nested borders).
- **Hairline Slate Border (`#283558`)**: Subtle `1 dp` structural perimeter defining top-level cards and the bottom navigation top divider.
- **Electric Turquoise (`#00D4E6`)**: Primary brand accent and action color (contrast `9.9:1` on `#131B30`). Reserved for primary pill CTAs (*Démarrer*, *Générer*), active navigation tab, weight curve start, and optimal recovery status.
- **Deep Lagoon Ink (`#032329`)**: High-contrast text/icon ink rendered on top of Electric Turquoise buttons (`9.3:1` contrast).
- **Vibrant Mauve (`#A855F7`)**: Brand signature gradient partner for the Momentum logo, chart gradients, and large display accents.
- **Soft Lavender Mauve (`#C084FC`)**: Accessible secondary accent for biometric metadata, 2027 milestone context, and AI status lines (`6.2:1` contrast on `#131B30`).
- **Warm Amber (`#FFB74D`)**: Semantic moderate-readiness and calorie-burn indicator.
- **Controlled Coral (`#FF6B6B`)**: Semantic low-recovery fatigue alert (`RecoveryStatus.LOW`) and guardrail warnings.
- **Crisp Cloud White (`#F3F6FC`)**: Primary headings and key numeric figures (`15.5:1` contrast on `#131B30`).
- **Cool Steel Gray (`#A0AECB`)**: Secondary body text, timestamps, and helper captions (`7.3:1` contrast on `#131B30`).

## 3. Typography Rules
- **Single Versatile Sans Family**: Uses Android's native Roboto / System Sans across weights (`Normal`, `Medium`, `SemiBold`, `Bold`, `ExtraBold`) — never adding a 3rd monospace font for numbers.
- **Tabular Numerals (`tnum`)**: All live metrics (weight, BMI, steps, calories, recovery score, workout stopwatch, rest countdown timer) enforce `fontFeatureSettings = "tnum"` so digits never shift horizontally during live updates.
- **Disciplined Scale**:
  - **Hero Metric (`displaySmall`)**: `36 sp ExtraBold`, tightened letter-spacing (`-0.75 sp`) for primary weight and live workout timer.
  - **Section Heading (`titleLarge` / `headlineSmall`)**: `22 sp Bold`, tightened tracking (`-0.3 sp`) for screen titles and major Bento values.
  - **Card Title (`titleMedium`)**: `16 sp Bold` for card titles and primary callouts.
  - **Body & Labels (`bodyMedium` / `labelLarge`)**: `14 sp` unified body prose and button labels, differentiated by weight and color rather than extra intermediate sizes.
  - **Supporting Caption (`bodySmall` / `labelMedium`)**: `12–13 sp` (never tiny `< 12 sp` above the fold).
- **Sentence Case**: All section titles, metric labels, and navigation labels use natural sentence case (`Poids actuel`, `Séance du jour`, `Chrono`) — never tracked-out `ALL CAPS` eyebrow kickers.

## 4. Component Stylings
- **Buttons**:
  - **Primary CTA**: Pill-shaped (`999 dp` radius), Electric Turquoise (`#00D4E6`) fill with Deep Lagoon Ink (`#032329`) label, minimum `48 dp` height (`50–52 dp` for primary workout actions). At most **one** primary CTA button per card or section.
  - **Secondary Action**: Pill-shaped (`999 dp`) outlined button with `1 dp` Hairline Slate Border (`#283558`), minimum `48 dp` height.
  - **Mode & Period Selectors**: Connected Material 3 `SingleChoiceSegmentedButtonRow` or `FilterChip` strips for switching periods (`7j / 14j / 30j / 90j`), metrics (`Pas / Calories / Sommeil`), and days (`Lun–Dim`).
- **Cards & Containers (`MomentumCard`)**:
  - Generously rounded corners (`24 dp` Hero, `22 dp` major modules, `20 dp` Bento & Settings, `18 dp` list cards), Deep Slate Navy (`#131B30`) background, flat elevation (`0 dp`), crisp `1 dp` Hairline Slate Border (`#283558`).
  - **Zero nested bordered cards**: Internal sub-metrics (such as consistency stats or plan summaries) are grouped inside a subtle Indigo Mist Surface (`#1B2540`) strip separated by `1 dp` vertical dividers or whitespace.
  - **Zero decorative non-interactive chips**: Static metadata (week number, intensity, step target, calorie target, duration, RPE target, estimated cost) is rendered with clean typographic hierarchy (`·` inline separators) instead of fake `AssistChip(onClick = {})` boxes.
- **Data Visualizations (`MomentumCharts.kt`)**:
  - **Weight Trend Curve**: Smooth cubic Bézier line in Electric Turquoise (`#00D4E6`) → Vibrant Mauve (`#A855F7`), soft translucent gradient fill, dashed horizontal line for the next 2027 milestone, and full TalkBack `contentDescription` semantics.
  - **Recovery Score Ring**: `12 dp` rounded-cap arc with semantic color (Turquoise / Amber / Coral) and tabular score readout.
  - **Daily Histograms**: Clean rounded-top vertical bars with a subtle dashed target line.
- **Accessibility (`a11y-debugging` standards)**:
  - Minimum `48 x 48 dp` touch target on every interactive button, icon button, switch row, and chip.
  - Descriptive `semantics { contentDescription = ... }` on all custom Canvas charts and icon-only actions.

## 5. Layout Principles
- **8 dp Spatial Grid**: Screen horizontal margins `20 dp`, vertical section gaps `16 dp`, internal card padding `16–20 dp`, inner element spacing `10–12 dp`.
- **Asymmetric Bento Rhythm**: On the Home Dashboard, pair the Hero Weight Curve with an asymmetric Bento row (Recovery Score Ring on the left `1f`, stacked Steps + Calories tiles on the right `1.15f`) followed by Today's Workout, Interactive Histograms, 2027 Milestones, and Nutrition shortcut.
- **Thumb-Zone Ergonomics (One-Handed Pixel 10 Use)**: Primary navigation stays anchored in the bottom `NavigationBar` (`MomentumSurface` + `1 dp` top border + `Crossfade` transitions); during Guided Workouts, the live stopwatch and `Terminer` CTA sit in the bottom thumb bar while keeping the screen awake (`FLAG_KEEP_SCREEN_ON`).
