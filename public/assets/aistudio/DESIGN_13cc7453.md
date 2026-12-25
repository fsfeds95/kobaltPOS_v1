---
name: CobaltPOS
colors:
  surface: '#121319'
  surface-dim: '#121319'
  surface-bright: '#37393f'
  surface-container-lowest: '#0c0e14'
  surface-container-low: '#1a1b21'
  surface-container: '#1e1f25'
  surface-container-high: '#282a30'
  surface-container-highest: '#33343b'
  on-surface: '#e2e2ea'
  on-surface-variant: '#c4c6d4'
  inverse-surface: '#e2e2ea'
  inverse-on-surface: '#2f3036'
  outline: '#8d909d'
  outline-variant: '#434652'
  surface-tint: '#b2c5ff'
  primary: '#b2c5ff'
  on-primary: '#002c72'
  primary-container: '#003b95'
  on-primary-container: '#8cabff'
  inverse-primary: '#315ab4'
  secondary: '#bdf4ff'
  on-secondary: '#00363d'
  secondary-container: '#00e3fd'
  on-secondary-container: '#00616d'
  tertiary: '#ffb59c'
  on-tertiary: '#5c1a00'
  tertiary-container: '#782501'
  on-tertiary-container: '#ff8f67'
  error: '#ffb4ab'
  on-error: '#690005'
  error-container: '#93000a'
  on-error-container: '#ffdad6'
  primary-fixed: '#dae2ff'
  primary-fixed-dim: '#b2c5ff'
  on-primary-fixed: '#001847'
  on-primary-fixed-variant: '#0e419b'
  secondary-fixed: '#9cf0ff'
  secondary-fixed-dim: '#00daf3'
  on-secondary-fixed: '#001f24'
  on-secondary-fixed-variant: '#004f58'
  tertiary-fixed: '#ffdbcf'
  tertiary-fixed-dim: '#ffb59c'
  on-tertiary-fixed: '#380c00'
  on-tertiary-fixed-variant: '#7f2a05'
  background: '#121319'
  on-background: '#e2e2ea'
  surface-variant: '#33343b'
typography:
  display-lg:
    fontFamily: Manrope
    fontSize: 40px
    fontWeight: '700'
    lineHeight: 48px
    letterSpacing: -0.02em
  display-lg-mobile:
    fontFamily: Manrope
    fontSize: 32px
    fontWeight: '700'
    lineHeight: 40px
    letterSpacing: -0.02em
  headline-lg:
    fontFamily: Manrope
    fontSize: 28px
    fontWeight: '600'
    lineHeight: 36px
    letterSpacing: -0.01em
  headline-md:
    fontFamily: Manrope
    fontSize: 22px
    fontWeight: '600'
    lineHeight: 28px
  headline-sm:
    fontFamily: Manrope
    fontSize: 18px
    fontWeight: '600'
    lineHeight: 24px
  title-lg:
    fontFamily: Inter
    fontSize: 16px
    fontWeight: '600'
    lineHeight: 24px
  body-lg:
    fontFamily: Inter
    fontSize: 16px
    fontWeight: '400'
    lineHeight: 24px
  body-md:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: '400'
    lineHeight: 20px
  body-sm:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
  label-lg:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: '500'
    lineHeight: 20px
    letterSpacing: 0.01em
  label-md:
    fontFamily: Inter
    fontSize: 12px
    fontWeight: '500'
    lineHeight: 16px
    letterSpacing: 0.02em
  label-sm:
    fontFamily: Inter
    fontSize: 11px
    fontWeight: '500'
    lineHeight: 14px
    letterSpacing: 0.03em
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
spacing:
  gutter: 1rem
  margin: 1rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 1rem
  space-lg: 1.5rem
  space-xl: 2rem
---

## Brand & Style

This design system powers a sleek, boutique-grade Android point-of-sale and inventory application tailored for apparel and headwear retail. Built on a modern Material 3 foundation, the interface pairs a dark-mode counter aesthetic with crisp, high-contrast surfaces that reduce eye strain during long shifts while keeping product photography, SKUs, and pricing immediately scannable.

The visual language balances **Corporate / Modern** precision with **Minimalism**—prioritizing uncluttered layouts, generous breathing room, and tactile, confident controls. Every interaction is designed for speed at the register: large, unmistakable display numerals for totals and prices, unmistakable semantic feedback for stock levels and payment states, and a thumb-friendly bottom navigation bar anchored by a central "Escanear" action.

## Colors

The palette is anchored in a deep, authoritative dark mode (`#0B1220` canvas) with elevated card surfaces (`#131C2E`) that create clear spatial separation without harsh contrast.

- **Primary (`#003B95`):** Deep cobalt blue used for primary actions, active navigation states, and key brand anchors.
- **Secondary (`#00E5FF`):** Electric cyan reserved for high-priority accents, active scanner indicators, and live synchronization highlights.
- **Semantic States:**
  - **Success (`#16A34A`):** Completed sales, in-stock badges, and synced status.
  - **Warning (`#F59E0B`):** Low-inventory alerts and pending actions.
  - **Error (`#EF4444`):** Out-of-stock indicators, voided transactions, and sync failures.
- **Light Mode Support:** When toggled to light mode, the canvas shifts to `#F5F7FB` with pure white (`#FFFFFF`) card surfaces, maintaining the same primary, secondary, and semantic tokens.

## Typography

The typographic hierarchy pairs **Manrope** for display numerals, totals, and section headers with **Inter** for product names, SKUs, and dense inventory tables.

- **Tabular Numerals:** Apply `font-variant-numeric: tabular-nums` to all prices, quantities, and totals so columns align cleanly during rapid scanning.
- **Price Emphasis:** Checkout totals and key metrics use `display-lg-mobile` (`32px` Manrope Bold) on handhelds and `display-lg` (`40px`) on tablets, ensuring instant legibility from arm's length.
- **Discrete Metadata:** Footer version stamps (`V 0.0.1`) and sync timestamps use `label-sm` at reduced opacity.

## Layout & Spacing

This design system uses a **4-column fluid grid** on Android phones with `16px` (`1rem`) gutters and `16px` (`1rem`) outer margins, expanding to an **8-column fluid grid** on tablets (`>= 600dp`) with `24px` (`1.5rem`) outer margins.

- **Touch Targets:** All interactive elements—especially POS keypad keys, cart item steppers, and bottom navigation items—maintain a minimum `48dp` touch target.
- **Vertical Rhythm:** Group related controls with `space-sm` (`8px`), separate distinct card sections with `space-md` (`16px`), and reserve `space-lg` (`24px`) for major layout breaks above the bottom navigation bar.

## Elevation & Depth

Hierarchy is communicated through **tonal layers** rather than heavy drop shadows, keeping the dark-mode interface crisp and battery-efficient.

- **Surface Tiers:** The base canvas (`#0B1220`) sits beneath primary cards (`#131C2E`), while modals, bottom sheets, and the central "Escanear" FAB step up to slightly lighter slate tones or subtle `1px` low-contrast borders (`rgba(255, 255, 255, 0.08)`).
- **Ambient Glow:** The central "Escanear" FAB may use a subtle, diffused primary-tinted shadow (`0 8px 24px rgba(0, 59, 149, 0.35)`) to anchor it above the bottom navigation bar.

## Shapes

A roundedness level of `2` (`8px` / `0.5rem` base) establishes a approachable yet structured Material 3 silhouette across all surfaces:

- **Cards & Containers:** `20px` (`1.25rem`) corner radius for product cards, checkout summaries, and inventory panels.
- **Buttons & Inputs:** `14px` (`0.875rem`) corner radius for primary CTAs, text fields, and POS keypad buttons.
- **Chips & Badges:** Full pill-shaped (`9999px`) radius for category filters (e.g., Gorras, Playeras, Sudaderas) and stock-status indicators.

## Components

- **Bottom Navigation & Central FAB:** A 5-slot bottom bar featuring **Inicio**, **Ventas**, a raised central **"Escanear"** FAB (cobalt `#003B95` with cyan `#00E5FF` icon/ring accent), **Inventario**, and **Ajustes**.
- **Buttons:** Primary actions use `#003B95` fills with white `label-lg` text and `14px` radius. Secondary actions use outlined or tonal slate containers. Destructive actions (void/delete) use `#EF4444`.
- **Chips:** Pill-shaped filter chips for apparel sizes, cap styles, and stock states. Selected chips invert to `#003B95` with `#00E5FF` border or icon accents.
- **Cards:** `#131C2E` surface (white in light mode), `20px` radius, `16px` internal padding, displaying product thumbnail, SKU, size/color variant, stock badge, and Manrope price.
- **Input Fields:** `14px` radius, `48dp` minimum height, subtle border that highlights in `#00E5FF` on focus, optimized for quick barcode/SKU search.
- **Lists, Checkboxes & Radio Buttons:** Clean list rows with `16px` horizontal padding and `48dp` minimum height; selection controls use `#003B95` active fills.
- **Discrete Footer:** Positioned subtly above or within the settings/drawer view, displaying `V 0.0.1` alongside a live sync indicator dot (`#16A34A` synced, `#F59E0B` syncing, `#EF4444` offline).