# UI/UX & Anti-Slop Design Guidelines

A practical reference for building intentional, human-crafted interfaces. Use this document to eliminate generic AI-generated patterns ("AI slop"), apply modern material systems (Liquid Glass, Frosted Glass, Liquid Metal, Material 3 Expressive), enforce tactile motion physics, and ground every layout in proven usability and cognitive psychology.

---

## 1. Anti-Slop: Avoiding AI-Looking Designs

AI-generated interfaces fail in predictable ways: they default to safe, overused tropes, decorate empty space instead of structuring hierarchy, and write hollow marketing copy. Break the template by making deliberate choices.

### The 20 Don'ts

| # | Don't | Why It Fails | What to Do Instead |
| :--- | :--- | :--- | :--- |
| 1 | **Arrows on every button** | Dilutes primary CTAs and adds visual noise to routine actions. | Reserve directional arrows (`→`) for navigation links or multi-step progression; keep standard buttons text-only or with a functional icon. |
| 2 | **Little dots between words** | `Fast · Simple · Reliable` is an instant tell of generated filler copy. | Write a single clear phrase or use proper punctuation and layout spacing. |
| 3 | **Overusing eyebrows** | Putting an uppercase 11px category label above every heading flattens hierarchy. | Use eyebrow labels sparingly for genuine taxonomy (e.g., an article category or step number), not every section. |
| 4 | **Cream backgrounds** | Warm `#FAF8F5` / `#FDFBF7` off-whites are the default "editorial AI" crutch. | Choose a deliberate surface palette grounded in the product's domain—crisp neutral grays, deep obsidian, or brand-calibrated tints. |
| 5 | **One italic word in the headline** | *"Build software that *actually* scales"* is a tired copywriting gimmick. | Let typography, weight, and word choice carry emphasis without mixing serif italics into sans-serif headlines. |
| 6 | **Sparkle icons** | `✨` / four-point star icons scream "AI feature" and age poorly. | Use icons that represent the actual action (wand, sliders, filter, send, bolt) or omit the icon altogether. |
| 7 | **Everything in a card** | Wrapping every paragraph, stat, and list item in a bordered box creates visual clutter. | Use whitespace, alignment, hairlines, and typographic scale to group content; reserve cards for interactive or distinct comparable units. |
| 8 | **The word "quiet"** | Phrases like *"quiet luxury"*, *"quietly powerful"*, or *"quiet confidence"* are AI copy clichés. | Describe concrete product behavior and measurable outcomes instead of atmospheric adjectives. |
| 9 | **Numbered sections** | Prefixing every marketing block with `01 /`, `02 /`, `03 /` turns prose into a rigid template. | Use numbering only when sequence, ranking, or step order actually matters. |
| 10 | **Pulsing green dots** | Animated `● Live` / `● Available` badges on static pages look fake and distract peripheral vision. | Show real-time status only where live telemetry exists, and use static indicators for resting states. |
| 11 | **Blurry glows behind the hero** | Giant radial purple/blue/cyan CSS blurs behind centered text are the #1 AI landing-page signature. | Create depth with real photography, crisp vector/3D focal objects, strong grid geometry, or clean contrast. |
| 12 | **Instrument Serif** | Overused as the default "taste" font in AI-generated pages, especially paired with Inter. | Select typefaces with intent—explore grotesks, neo-grotesks, humanist sans, or editorial serifs suited to the brand's voice. |
| 13 | **Colored left borders** | Thick 3–4px colored left stripes on cards or callouts look like generic alert boxes. | Use subtle background tints, clean 1px full borders, or typographic hierarchy to distinguish callouts. |
| 14 | **Three icon cards in a row** | The symmetrical 3-column `[Icon] + [Title] + [2-line blurb]` grid is pure boilerplate. | Vary layout rhythm: use asymmetric splits, bento grids with real UI previews, comparison tables, or scannable lists. |
| 15 | **Pills above the headline** | Floating rounded badges (`🚀 Introducing v2.0`) above every hero H1 add clutter above the focal point. | Lead directly with the headline, or integrate version/news context cleanly into a header or inline link. |
| 16 | **The word "real"** | *"Real results"*, *"real-time magic"*, *"built for real teams"* signals empty filler. | Replace "real" with specifics: exact latency, actual user workflows, or concrete capabilities. |
| 17 | **Made up stats** | Fabricated metrics (`99.9% faster`, `10,000+ teams`, `4.9/5 rating`) destroy trust immediately. | Use verified, cited numbers only; if data doesn't exist yet, use qualitative descriptions or omit the stat block. |
| 18 | **Two word sentences** | Choppy rhythm (*"Built fast. Works everywhere. Zero friction."*) reads like robotic ad copy. | Write natural, varied sentences with clear subjects, verbs, and substance. |
| 19 | **Sections fading on a scroll** | Hiding content at `opacity: 0` until scroll-triggered creates laggy reveals and broken screenshots. | Keep primary content immediately visible; use scroll-linked motion only for purposeful parallax or sticky transitions. |
| 20 | **Dithering** | Gratuitous retro halftone/dither shaders and noisy grain overlays used as a substitute for art direction. | Use clean surfaces, crisp gradients, or intentional texture only when it directly supports the visual concept. |

### Craft Habits That Separate Human Design from Slop
- **Lock in a system first**: Define explicit tokens for type scale, spacing, radii, and 2–3 core colors before writing components. Never invent one-off hex codes or arbitrary radii mid-page.
- **Vary layout cadence**: Alternate density—pair a tight specification table with a generous full-bleed visual, or a left-aligned editorial column with an interactive preview.
- **Avoid orphan words and stub lines**: Tune container `max-width` (`60ch–72ch` for body prose) and `text-wrap: balance` on headings so final lines never dangle a single word.
- **Use real UI, not rough SVG mascots**: Show actual product states, data visualizations, or photography rather than generic hand-coded abstract blobs.

---

## 2. Modern Material & Surface Systems

### Liquid Glass (Spatial Control Layer)
Inspired by [Apple's Liquid Glass](https://developer.apple.com/design/human-interface-guidelines/materials) architecture, translucent refracting materials exist to separate **controls** from **content**—never to decorate content itself.

- **Control layer only**: Apply Liquid Glass to floating navigation bars, tab bars, toolbars, sliders, and transient interactive controls. Keep lists, articles, images, and content cards on solid or standard opaque surfaces.
- **No glass-on-glass stacking**: Limit each view to one primary translucent layer per Z-group. Never nest a glass card inside a glass modal over a glass navbar.
- **Concentricity**: Nested rounded elements must share a geometric center. Derive inner corner radii from outer radii (`innerRadius = outerRadius - padding`) rather than using unrelated fixed values.
- **Intentional tinting**: Keep glass neutral by default; apply color tinting only to primary or active controls that need immediate attention.
- **Accessibility & fallbacks**:
  - Maintain at least **4.5:1** text-to-background contrast after blur.
  - Limit specular highlight motion to `<= 6px` and disable parallax/refraction when `prefers-reduced-motion: reduce` is active.
  - Provide a solid opaque fallback (`prefers-reduced-transparency: reduce` or low-power devices).

### Frosted Glass (Web Glassmorphism)
A [well-crafted frosted surface](https://www.joshwcomeau.com/css/backdrop-filter/) relies on four structural ingredients working together:
1. **Blurred backdrop**: `backdrop-filter: blur(12px–20px) saturate(140%)` (saturation prevents muddy gray washes).
2. **Controlled fill**: Semi-transparent tint (`rgba(255, 255, 255, 0.12–0.25)` on light, `rgba(15, 15, 20, 0.45–0.65)` on dark).
3. **1px refracted edge**: A subtle top/left highlight border (`1px solid rgba(255, 255, 255, 0.25)`) to catch light.
4. **Layered background**: Glass needs visual depth behind it—on a flat solid background, the effect disappears.

**Implementation guardrails**:
- **Performance budget**: `backdrop-filter` forces the browser to rasterize and blur underlying pixels every frame. Keep active blurred layers `<= 4` per viewport and avoid animating blur radius during scroll.
- **Prevent edge flicker**: Extend sticky header backdrop layers slightly or add a soft edge mask so elements entering/leaving the viewport don't pop abruptly.
- **Guarantee legibility**: If text sits over unpredictable user imagery, place a semi-opaque scrim directly behind the text block instead of relying solely on blur.

### Liquid Metal & Molten Chrome
[Liquid metal surfaces](https://freedesignmd.com/blog/liquid-metal-effect) simulate reflective, flowing chrome using domain-warped noise or signed distance fields (SDFs), reconstructed surface normals, a dark-to-bright reflection ramp, and sharp specular highlights (with optional Fresnel thin-film iridescence).

- **One shiny object per view**: Metallic shaders command full visual attention. Two competing chrome elements cheapen the effect; pair one focal metallic element with matte, restrained surroundings.
- **Contrast builds the illusion**: Reflections need deep dark channels so specular highlights read as polished metal rather than washed-out gray.
- **Protect copy & CTAs**: Never place body text or primary buttons directly inside a moving specular highlight path. Anchor typography in a stable, dark-scrimmed region and verify legibility across the entire animation loop—not just a single flattering frame.
- **Graceful fallback**: Render live shaders with WebGL2 where supported, and provide a CSS gradient/sweep fallback (plus a static frame for `prefers-reduced-motion`).

### Material 3 Expressive (M3E)
Google's [Material 3 Expressive](https://design.google/library/expressive-material-design-google-research) extends Material 3 with deliberate emotion, stronger visual containment, and spring physics to make key actions faster to spot across all age groups.

- **Spring-driven motion**: Separate **spatial springs** (position, size, shape—may have subtle responsiveness) from **effects springs** (color, opacity—no overshoot).
- **Expanded shape & morphing**: Use distinct corner radii and shape morphing (e.g., pill-to-rounded-square on toggle buttons) to communicate state changes clearly.
- **Modern component patterns**:
  - **Floating toolbars**: Pill-shaped bars that float above content and collapse cleanly on scroll.
  - **Split buttons**: Pair a primary action with a trailing dropdown trigger for secondary variants (e.g., *Send* + *Schedule send*).
  - **Button groups**: Linked buttons where the active/pressed item expands slightly (`~15%`) while neighbors compress smoothly.
- **Context calibration**: Spend expressiveness on consumer, media, creative, and onboarding flows; dial back shape loudness and color saturation in dense, high-trust tools (finance, medical, developer consoles).

---

## 3. Usability & Accessibility Foundations

Visual polish never compensates for broken usability. Every interface must clear these baseline engineering and accessibility bars:

- **Contrast**: Minimum **4.5:1** for body text (`< 18pt` regular / `< 14pt` bold) and **3:1** for large text, icons, and interactive boundaries (WCAG 2.2 AA).
- **Touch & click targets**: Minimum **44×44px** (Apple HIG) / **48×48dp** (Material) hit area, even when the visible icon is 20–24px.
- **Keyboard & focus**: Full Tab/Shift+Tab navigation, logical DOM order, and visible `:focus-visible` rings (`2px` offset outline) that never rely on color alone.
- **Reduced preferences**: Honor `@media (prefers-reduced-motion: reduce)` by replacing spatial translations/springs with instant or short opacity fades, and `@media (prefers-reduced-transparency: reduce)` by swapping translucent surfaces for solid fills.
- **Microcopy**: Lead buttons with action verbs (*Save changes*, *Export CSV*, *Share link*), keep labels concise, and write error messages that state what happened and how to fix it.

---

## 4. Motion & Interaction Craft (The 20 Do's)

Good UI motion feels physical, fast, and invisible—it clarifies spatial relationships rather than performing for the user.

| # | Do | How to Implement |
| :--- | :--- | :--- |
| 1 | **Ease-out for entrances** | Elements entering the screen should arrive fast and decelerate smoothly (`cubic-bezier(0.16, 1, 0.3, 1)` or spring with zero bounce). |
| 2 | **Dropdowns at 150–250ms** | Menus and selects must feel snappy; anything over 300ms feels sluggish, and under 100ms feels jarring. |
| 3 | **Stagger list rows by 30ms** | Cascade sequential items with a `25–35ms` delay (`index * 0.03s`), capped at `~250ms` total so long lists don't stall. |
| 4 | **Scale to 0.97 on press** | Give buttons and tappable cards tactile weight with `transform: scale(0.97)` on `:active` / `whileTap`. |
| 5 | **Stretch moving knobs 12%** | Subtle squash-and-stretch (`scaleX(1.12)`) on toggle thumbs or slider knobs during rapid state changes adds physical responsiveness. |
| 6 | **Stagger as details settle** | Bring the container in first, then stagger inner metadata/actions `30–50ms` behind as the frame settles. |
| 7 | **Arcs for object movement** | When moving an item across both X and Y axes (e.g., item-to-cart or shared element), ease X and Y on slightly different curves so it travels in a natural arc. |
| 8 | **Pulse to confirm success** | Use a single, subtle scale/ring pulse (`1 → 1.06 → 1` over `300ms`) on completion rather than looping animations. |
| 9 | **Ease-in-out for moves** | Elements already on screen that reposition or resize should accelerate and decelerate smoothly (`cubic-bezier(0.4, 0, 0.2, 1)`). |
| 10 | **Start popovers at 0.95** | Never scale popovers/modals from `0`; start at `scale(0.95)` + `opacity: 0` so they appear crisp and grounded. |
| 11 | **Enter from the trigger** | Set `transform-origin` toward the button or anchor that opened the menu/popover so the user sees cause and effect. |
| 12 | **Exit to the trigger** | Collapse menus and popovers back toward their origin point rather than fading out in mid-air. |
| 13 | **No bounce on everyday UI** | Reserve spring overshoot for playful consumer moments; keep tabs, modals, drawers, and forms critically damped. |
| 14 | **Don't tween while held** | During active pointer drag or press-and-hold, bind element position 1:1 to cursor/finger input (`duration: 0`), then hand off to a spring on release. |
| 15 | **Make exits 20% shorter** | Users are done with exiting elements—if entrance is `220ms`, make exit `170–180ms` with ease-in. |
| 16 | **Overlap old & new states** | Cross-transition outgoing and incoming views simultaneously (`mode="popLayout"` or overlapping timelines) instead of waiting for one to finish before starting the next. |
| 17 | **Masks for reveals & colour** | Use `clip-path` or `mask-image` transitions for crisp wipe reveals, progress fills, and theme/color sweeps without layout thrashing. |
| 18 | **Crossfade icons + blur** | When swapping icons (e.g., Copy → Check, Menu → Close), combine `opacity`, slight `scale(0.85 → 1)`, and `filter: blur(2px → 0)` over `150ms`. |
| 19 | **Rubber band past bounds** | Apply progressive resistance (`offset * 0.25`) when users drag/scroll past limits, snapping cleanly back on release. |
| 20 | **Reuse the same layoutId** | In React/Framer Motion (or View Transitions API), share a consistent `layoutId` / `view-transition-name` across active tab indicators, morphing pills, and shared cards so elements glide continuously between states. |

---

## 5. UX Laws & Cognitive Principles (How to Implement)

Apply these 20 behavioral and perceptual principles to reduce friction, guide attention, and improve completion rates.

### 1. Aesthetic-Usability Effect
- **What it is**: Users perceive visually polished interfaces as easier to use and are more forgiving of minor usability flaws.
- **How to implement**: Invest in consistent alignment, clean typography, balanced whitespace, and crisp micro-interactions—but never use visual polish to mask broken flows; pair aesthetic care with usability testing.

### 2. Law of Proximity
- **What it is**: Elements placed close together are perceived as a related group, while spaced-apart elements feel separate.
- **How to implement**: Keep labels tight to their inputs (`4–8px`), group related controls (`12–16px`), and use generous macro-spacing (`32–64px`) between distinct sections instead of drawing divider lines everywhere.

### 3. Von Restorff Effect (Isolation Effect)
- **What it is**: When multiple similar items are present, the one that differs visually is most likely to be remembered and noticed.
- **How to implement**: Make the single primary CTA or recommended pricing tier visually distinct (high-contrast fill, elevated surface) while keeping secondary actions muted or outlined.

### 4. Zeigarnik Effect
- **What it is**: People remember incomplete or interrupted tasks better than completed ones, creating a drive to finish.
- **How to implement**: Show clear progress indicators, partially filled checklists (e.g., *"3 of 5 steps complete"*), and saved draft states during onboarding or multi-step setups.

### 5. Tesler's Law (Conservation of Complexity)
- **What it is**: Every application has an irreducible amount of complexity; if you simplify it for the user, the system must absorb it.
- **How to implement**: Handle formatting, timezone detection, validation, and smart auto-complete in code rather than forcing users to read instructions or fill out extra fields.

### 6. Law of Prägnanz (Simplicity)
- **What it is**: The human brain interprets ambiguous or complex shapes in the simplest, most organized form possible.
- **How to implement**: Build layouts on clean, predictable grids, use simple geometric icons, and avoid overlapping decorative shapes that compete for figure-ground clarity.

### 7. Serial Position Effect
- **What it is**: Users best remember the first (primacy) and last (recency) items in a sequence, and forget the middle.
- **How to implement**: Place the most critical navigation links or key takeaways at the start and end of bars, lists, and onboarding flows; tuck secondary utilities in the middle.

### 8. Progressive Disclosure
- **What it is**: Showing only essential options first and revealing advanced details on demand prevents overwhelm.
- **How to implement**: Surface the core workflow by default and tuck advanced filters, developer settings, or secondary metadata behind expandable accordions, "Advanced" toggles, or drill-down drawers.

### 9. Law of Common Region
- **What it is**: Elements sharing a clearly defined boundary (background fill, border, or container) are perceived as a single functional group.
- **How to implement**: Use subtle surface containers (`surface-container`) to bind related dashboard metrics, form sections, or toolbar clusters—without putting *everything* in a card.

### 10. Goal-Gradient Effect
- **What it is**: Motivation and speed increase as users get closer to completing a goal.
- **How to implement**: Pre-seed progress bars with an initial step already completed (e.g., *"Account created"* = 20% done) and break long workflows into short, visible milestones.

### 11. Law of Similarity
- **What it is**: Elements that share visual traits (color, shape, size, orientation) are perceived as having the same function.
- **How to implement**: Keep all links a consistent color/underline style, all destructive actions red/warning-styled, and all status chips uniform in shape—never style a static label like a clickable button.

### 12. Recognition Over Recall
- **What it is**: It is far easier to recognize an option when shown than to remember commands, codes, or prior states from memory.
- **How to implement**: Use visual previews, recent-item lists, inline autocomplete, clear icon+label pairs, and visible keyboard shortcut hints instead of blank search boxes or cryptic codes.

### 13. Pareto Principle (80/20 Rule)
- **What it is**: Roughly 80% of user value comes from 20% of an interface's features.
- **How to implement**: Audit analytics to identify the top 20% of daily actions, make them one-click accessible at the top level, and demote rare edge-case controls to secondary menus.

### 14. Occam's Razor
- **What it is**: Among competing solutions that achieve the same outcome, the simplest one with the fewest assumptions is best.
- **How to implement**: Strip away redundant steps, decorative chrome, and duplicate navigation paths—if a component or setting doesn't earn its space, delete it.

### 15. Parkinson's Law
- **What it is**: A task expands to fill the time and space allotted to it.
- **How to implement**: Constrain forms, modals, and workflows to the bare minimum fields required, offer one-click templates, and use smart defaults so users finish in seconds rather than minutes.

### 16. Uniform Connectedness
- **What it is**: Visually connected elements (via lines, arrows, or shared tracks) are perceived as more related than unconnected elements, even overriding proximity.
- **How to implement**: Use subtle connector lines or shared tracks in steppers, timelines, threaded comments, and node graphs to make sequential or hierarchical relationships unmistakable.

### 17. Paradox of the Active User
- **What it is**: Users rarely read manuals or long onboarding tours—they jump straight in and learn by doing.
- **How to implement**: Replace multi-screen welcome carousels with an interactive empty state, sample data to tinker with immediately, and brief contextual tooltips triggered at the moment of need.

### 18. Cognitive Load
- **What it is**: Working memory is strictly limited; extraneous visual clutter, unclear copy, and too many simultaneous choices cause abandonment.
- **How to implement**: Enforce one primary decision per screen, limit top-level navigation to `5–7` items, write scannable headings, and eliminate competing animations.

### 19. Default Effect
- **What it is**: Users overwhelmingly stick with pre-selected options rather than changing settings.
- **How to implement**: Pre-select the safest, most privacy-respecting, and most commonly useful option in forms, toggles, and plans (never use deceptive pre-checked marketing boxes).

### 20. Peak-End Rule
- **What it is**: People judge an entire experience largely by its most intense moment (the peak) and how it ends—not the average of every second.
- **How to implement**: Smooth out high-stress peaks (checkout, destructive confirmations, error recovery) with clear reassurance, and make the ending moment (task completion, empty-inbox state, confirmation screen) genuinely satisfying and clear on what happens next.
