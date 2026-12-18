# Home Repair — Design System

**Direction:** Deep Forest & Lime — premium modern minimalism. The product should feel like a polished,
real-world startup product: confident typography, generous whitespace, clean borders, and one bright
accent used with restraint.

All frontend work (every page, feature and role) must follow this document. If something you need is
missing, extend the system (tokens / shared components) instead of styling one-off.

---

## 1. Where things live

| Concern                   | Location                                                            |
| ------------------------- | ------------------------------------------------------------------- |
| Design tokens (CSS vars)  | `frontend/src/styles/index.css` (`:root`, `.dark`, `@theme inline`) |
| Fonts                     | `frontend/index.html` (Google Fonts link)                           |
| UI primitives (shadcn/ui) | `frontend/src/components/ui/`                                       |
| Shared brand components   | `frontend/src/components/` (`BrandLogo`, `PageHeader`, `IconTile`)  |
| Signed-in page frame      | `frontend/src/features/auth/components/AppShell.tsx`                |
| Auth page frame           | `frontend/src/features/auth/components/AuthLayout.tsx`              |

## 2. Color

Never hardcode colors (hex, `rgb()`, or Tailwind palette classes such as `bg-emerald-50`, `text-red-600`)
in components. Use the token utilities below. New colors go into `index.css` as tokens first.

### Palette → tokens

| Role          | Value     | Token / utility                                    |
| ------------- | --------- | -------------------------------------------------- |
| Primary       | `#142D25` | `primary` → `bg-primary`, `text-primary`           |
| Primary hover | `#214537` | `primary-hover` → `hover:bg-primary-hover`         |
| Accent (lime) | `#C5F36B` | `highlight` → `bg-highlight`                       |
| Accent hover  | `#B5E45B` | `highlight-hover` → `hover:bg-highlight-hover`     |
| Background    | `#F5F6F0` | `background` → `bg-background` (page canvas)       |
| Surface       | `#FFFFFF` | `card` → `bg-card`                                 |
| Text          | `#17251E` | `foreground` → `text-foreground`                   |
| Muted text    | `#65746B` | `muted-foreground` → `text-muted-foreground`       |
| Border        | `#DFE5DC` | `border` (default for `border`, dividers)          |
| Success       | `#15803D` | `success`, text on tints: `success-strong`         |
| Warning       | `#B45309` | `warning`, text on tints: `warning-strong`         |
| Error         | `#DC2626` | `destructive`, text on tints: `destructive-strong` |
| Information   | `#2563EB` | `info`, text on tints: `info-strong`               |

Supporting tokens: `secondary` (pale forest surface, chips, icon tiles), `muted` (quiet surfaces),
`accent` (**shadcn's** subtle hover surface — _not_ the lime brand accent), `input` (form control border,
darker than `border` so controls reach 3:1 contrast), `ring` (focus ring).

> **Naming:** the brand's lime "Accent" is the `highlight` token. shadcn's `accent` token keeps its
> shadcn meaning (hover background) so `hover:bg-accent` stays subtle everywhere.

### Usage rules

- **Forest (`primary`)** — brand identity: logo mark, primary buttons, admin header, hero tiles.
- **Lime (`highlight`)** — prominent CTAs and selected/active elements only: the hero CTA, active nav
  pill, selected option cards (`has-checked:bg-highlight/20`), current wizard step. Always with dark
  text (`text-highlight-foreground`). Never use lime as text on light backgrounds (fails contrast); on
  forest surfaces lime text is fine.
- **Off-white (`background`)** — page canvas. Content sits on white `card` surfaces with a `border`.
- **Status** — tinted surface + strong text: `border-success/25 bg-success/6 text-success-strong`. The
  base hue alone is for icons, borders and solid fills (`bg-destructive text-destructive-foreground`).
  Prefer the `Alert` and `Badge` variants over writing these by hand.
- Don't put `text-muted-foreground` on `bg-muted`/`bg-secondary` (≈4.3:1); use `text-foreground`.
- **Charts** — data series use `chart-1`, `chart-2`, `chart-3` in that fixed order:
  - light: `#2F8A5F` / `#2563EB` / `#C2620C`;
  - dark: `#3FB27D` / `#4F8FF0` / `#D07F1A`.
  - Both sets were validated for lightness, chroma, colorblind separation and contrast on the card surface.
  - Forest is too dark to be a series color.
  - Text and values stay in text tokens.
  - Every chart with two or more series has a legend, and every chart offers a table view.
  - Status colors are not used as series colors.

### Verified contrast (WCAG 2.2)

| Pair                                | Ratio        |
| ----------------------------------- | ------------ |
| Text on background                  | 14.6:1       |
| Muted text on white / background    | 4.9 / 4.5:1  |
| Primary-foreground on primary       | 13.5:1       |
| Forest text on lime / lime-hover    | 11.5 / 9.9:1 |
| `*-strong` text on 6–8% status tint | ≥ 5.2:1      |
| `input` border on white             | 3.0:1        |

## 3. Typography

- **Headings:** Plus Jakarta Sans (600/700/800) — `font-heading`. `h1`–`h4` get it automatically, plus
  `tracking-tight` and `text-balance`.
- **Body/UI:** Be Vietnam Pro (400/500/600/700) — `font-sans` (default on `body`).
- Both fonts include the Vietnamese subset; always write UI copy with full diacritics.

| Level             | Classes                                                                   |
| ----------------- | ------------------------------------------------------------------------- |
| Display (landing) | `text-4xl sm:text-6xl lg:text-7xl font-extrabold leading-[1.08]`          |
| Page title (h1)   | `text-3xl sm:text-4xl font-bold` (use `PageHeader`)                       |
| Section (h2)      | `text-2xl sm:text-3xl font-bold`, in cards `text-lg`/`text-xl`            |
| Card / tile title | `text-lg font-bold`                                                       |
| Body              | `text-base` / `text-sm`, `text-muted-foreground` for secondary copy       |
| Eyebrow           | `text-xs font-semibold uppercase tracking-[0.14em] text-muted-foreground` |

Labels and buttons use `font-semibold`; avoid `font-normal` for interactive text.

## 4. Shape, spacing, elevation

- Radius scale (base `--radius: 12px`): `rounded-lg` 12px (inputs, small items), `rounded-xl` 16px
  (option cards, alerts, icon tiles), `rounded-2xl` 20px (cards), `rounded-3xl` 24px (bento tiles,
  hero panels). Buttons, badges, chips and nav items are `rounded-full` (pill).
- Spacing: page padding `px-4 sm:px-6`, page vertical `py-8 sm:py-12`; stack sections with `gap-6`;
  card padding `p-6` (`p-4` on mobile for dense data).
- Containers: `max-w-6xl` for customer/worker/public, `max-w-7xl` for admin, `max-w-md` for auth forms
  (`max-w-3xl` for the worker wizard).
- Elevation: **borders, not shadows.** No `shadow-*` on cards; separate surfaces with `border` and the
  background/surface contrast. No gradients, glassmorphism or blur.

## 5. Components

Always reuse these; don't restyle them per page.

| Component                                          | Notes                                                                                                                                                                                                                                                                                 |
| -------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `Button` / `buttonVariants`                        | Pills. Variants: `default` (forest — primary action in forms/app), `highlight` (lime — the single most prominent CTA in a view, mainly marketing), `outline`, `secondary`, `ghost`, `destructive`, `link`. Sizes: `sm`, `default`, `lg`, `icon`. Use `buttonVariants()` on `<Link>`s. |
| `Card` (+ Header/Title/Description/Content/Footer) | White surface, `rounded-2xl`, border, no shadow. `CardTitle` renders `h1` by default — pass `as="h2"` inside pages that have a `PageHeader`.                                                                                                                                          |
| `Input`, `Textarea`, `NativeSelect`, `Label`       | 44px controls, `rounded-lg`, `border-input`, forest focus ring; `aria-invalid` turns them red.                                                                                                                                                                                        |
| `Alert`                                            | `default`, `info`, `success`, `warning`, `destructive`. Lucide icon first child.                                                                                                                                                                                                      |
| `Badge`                                            | `default`, `highlight`, `outline`, `muted`, `info`, `success`, `warning`, `destructive`.                                                                                                                                                                                              |
| `BrandLogo`                                        | The only logo. `inverted` on forest surfaces, `compactOnMobile` in tight headers.                                                                                                                                                                                                     |
| `PageHeader`                                       | Every signed-in page starts with it: optional `eyebrow`, `title` (the page `h1`), `description`, `actions`.                                                                                                                                                                           |
| `IconTile`                                         | Lucide icon on a rounded square. `tone`: `default` (pale forest), `primary` (forest + lime icon), `highlight` (lime). `size`: `default`, `lg`.                                                                                                                                        |

Selectable cards (radio/checkbox styled as cards, e.g. `RoleOption`, `ServiceCategoryPicker`): white card,
`rounded-xl/2xl`, `hover:border-primary/40`, selected = `has-checked:border-primary has-checked:bg-highlight/20`,
focus = `has-focus-visible:ring-[3px] has-focus-visible:ring-ring/40`. Keep the native input (`sr-only`) so
keyboard behaviour stays native.

Data tables: white `rounded-2xl` bordered container, header row `bg-background text-xs uppercase
tracking-wide text-muted-foreground`, rows `hover:bg-accent/60`, plus a stacked-card layout below `md`.

## 6. Layout patterns

- **Bento grid** for overviews (landing, dashboards): `grid gap-4 sm:grid-cols-2 lg:grid-cols-4`, tiles
  `rounded-3xl p-6`, one dominant tile (`sm:col-span-2 lg:row-span-2`, forest) and at most one lime tile
  per grid; the rest white or `secondary`.
- **Role adaptation** (shared brand, different density):
  - _Public & auth_ — editorial: large display type, forest side panel on auth pages (desktop).
  - _Customer_ — light header, `max-w-6xl`, friendly bento overview.
  - _Worker_ — forest sidebar on desktops and a collapsible menu on smaller screens.
    The verification flow is centred in `max-w-4xl`.
  - _Admin_ — forest "console" header, `max-w-7xl`, denser tables and side panels.
    `AppShell` derives this from the signed-in user's role — don't build separate shells.
- Active navigation uses `bg-highlight text-highlight-foreground`. Use pills for horizontal navigation and rounded rows for the worker sidebar.

## 7. Iconography & imagery

- Icons: **Lucide only** (`lucide-react`). Default `size-4` in buttons/inline, `size-5` in tiles,
  `strokeWidth` default. Decorative icons get `aria-hidden="true"`; icon-only buttons need `aria-label`.
- Photography: natural, editorial, real homes and real tradespeople in daylight; warm, uncluttered,
  no stock-photo poses, no heavy filters. Place photos in `rounded-3xl` frames with `object-cover`
  and always provide meaningful Vietnamese `alt` text. (No photo assets exist yet — add them under
  `frontend/public/images/` or `src/assets/` when available; don't hotlink third-party images.)

## 8. Motion

Subtle and purposeful only: colour/border transitions on hover, `-translate-y-0.5` lift on bento tiles,
arrow nudge on link cards, `active:translate-y-px` on buttons. Every transform must have a
`motion-reduce:` fallback. No entrance animations, parallax or looping motion (spinners excepted).

## 9. Accessibility (required)

- Contrast: text ≥ 4.5:1 (large text ≥ 3:1), control borders/focus indicators ≥ 3:1 — check new
  token pairings before using them.
- Every interactive element shows a visible focus state: `outline-none focus-visible:ring-[3px]
focus-visible:ring-ring/40` (on forest surfaces use `focus-visible:ring-highlight/60`). A global
  `:focus-visible` outline is the fallback.
- Keyboard: use native elements (`button`, `a`, `input`, `select`); custom-looking controls wrap a real
  input. `AppShell` provides a "Bỏ qua điều hướng" skip link to `#main-content`.
- Each page has exactly one `h1`; heading levels don't skip.
- Status is never conveyed by colour alone — pair with an icon and/or text (see `VerificationStatusBadge`).
- Touch targets ≥ 40px for primary controls (`h-10`+ buttons, 44px inputs).

## 10. Checklist for new frontend work

1. Uses tokens/utilities only — no hex values or Tailwind palette colours in components.
2. Builds from `components/ui` + `BrandLogo`/`PageHeader`/`IconTile`; signed-in pages use `AppShell`.
3. Lime appears only on the key CTA / selected state, always with dark text.
4. Pills for buttons, `rounded-2xl`/`3xl` for cards, borders instead of shadows.
5. Responsive at 360px, 768px and 1280px+; no horizontal page scroll.
6. Visible focus, keyboard reachable, one `h1`, Vietnamese copy with diacritics.
7. `npm run lint && npm run format:check && npm test && npm run build` pass.
