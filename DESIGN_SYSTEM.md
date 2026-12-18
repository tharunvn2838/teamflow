# TeamFlow — Design System

## 1. Visual Philosophy

TeamFlow adopts a minimalist, high-density enterprise SaaS aesthetic inspired by Linear and Notion:
- Neutral architectural surfaces with crisp `1px` borders and restrained indigo (`--primary`) accenting.
- High readability across **Light**, **Dark**, and **System** appearance modes with zero flash-of-incorrect-theme (`index.html` pre-hydration sync script reading `teamflow-theme`).
- Non-color-only semantic communication: status and priority badges pair color tokens with deterministic Lucide icons (`Circle`, `Clock`, `Eye`, `CheckCircle2`, `AlertOctagon`, `ArrowUp`, `ArrowDown`, `Minus`).

---

## 2. Design Tokens (`frontend/src/styles/globals.css`)

### Surface & Brand Tokens (CSS Custom Properties)

| Token | Light Mode (HSL) | Dark Mode (HSL) | Usage |
|---|---|---|---|
| `--background` | `210 20% 98%` | `222 28% 8%` | Application canvas |
| `--card` / `--popover` | `0 0% 100%` | `222 25% 11%` | Cards, drawers, dropdowns, modals |
| `--surface-subtle` | `210 20% 96%` | `222 24% 14%` | Kanban column track, nested panels |
| `--border` / `--input` | `214 20% 89%` | `222 20% 19%` | Hairline containers & inputs |
| `--primary` | `234 78% 56%` | `234 80% 66%` | Primary actions, active accents |
| `--destructive` | `0 72% 51%` | `0 65% 56%` | Overdue flags, delete triggers, errors |
| `--radius` | `0.625rem` (`10px`) | `0.625rem` | Consistent card & dialog rounding |

### Status & Chart Tokens (`--card`, `popover`, `--status-*`)

- `popover` / `popover-foreground` maps directly to `--card` / `--card-foreground` in [tailwind.config.ts](./frontend/tailwind.config.ts) to ensure opaque elevated menus in Light and Dark modes.
- `--status-todo`: Neutral slate (`215 16% 47%` light / `215 16% 65%` dark)
- `--status-in-progress`: Royal blue (`217 91% 52%` light / `217 91% 64%` dark)
- `--status-in-review`: Violet (`262 83% 56%` light / `262 83% 68%` dark)
- `--status-done`: Emerald (`152 69% 38%` light / `152 69% 50%` dark)

---

## 3. Typography & Spacing Scale

- **Primary Font**: System UI sans stack (`Inter`, `-apple-system`, `BlinkMacSystemFont`, `Segoe UI`, sans-serif) with tabular figures for KPI counters.
- **Monospace**: `ui-monospace`, `SFMono-Regular`, `Menlo`, monospace for project keys (`CORE`), task identifiers (`CORE-12`), and keyboard hints (`Ctrl K`).
- **Spacing Rhythm**: Page wrappers constrained to `max-w-6xl` or `max-w-7xl` with `space-y-6` vertical rhythm and `gap-4` / `gap-6` responsive grids.

---

## 4. Reusable Component Library

### Primitive & Shared Components
- `src/components/ui/`: `Button`, `Badge`, `Card`, `Dialog`, `Input`, `Label`, `Select`, `Skeleton`, `Textarea`
- `src/components/shared/PageHeader.tsx`: Standard header with title, description, optional badge, and right-aligned contextual actions.
- `src/components/shared/EmptyState.tsx`: Consistent bordered empty container with Lucide icon, explanatory copy, and primary CTA.
- `src/components/shared/UserAvatar.tsx`: Deterministic two-letter initials badge (`xs` / `sm` / `md`) with optional `avatarUrl` image rendering.
- `src/components/shared/ConfirmDialog.tsx`: Accessible modal guard for destructive mutations (task deletion, workspace removal).

---

## 5. Accessibility & Motion Standards (WCAG 2.2 AA)

- **Keyboard Navigation**: Every Kanban card supports `@dnd-kit` `KeyboardSensor` (`Space`/`Enter` grab + arrow keys) as well as a card `Actions` menu (`Open Details`, `Move to To Do / In Progress / In Review / Done`, `Delete Task`) that requires no pointer drag.
- **Screen-Reader Announcements**: `KanbanBoardView` maintains an `aria-live="polite"` region announcing optimistic status moves and target columns.
- **Focus Visibility**: Global `:focus-visible` `2px` `--ring` outline with offset ensures clear keyboard focus across buttons, links, inputs, and dialogs.
- **Reduced Motion**: `@media (prefers-reduced-motion: reduce)` collapses transition and animation durations to `0.01ms`.

---

## 6. Responsive Breakpoints

| Breakpoint Target | Verified Viewport | Behavior |
|---|---|---|
| Mobile | `390 × 844` | Collapsible mobile navigation drawer, compact topbar (`+`, icon-only search), stacked KPI cards, horizontal-scrolling Kanban track |
| Tablet | `768 × 1024` | Hamburger drawer, constrained `WorkspaceSwitcher` width (`max-w-[155px]`–`195px`) to keep topbar clean |
| Laptop | `1280 × 800` | Full collapsible desktop sidebar (`w-64` / `w-16`), 4-column Kanban board, table filters |
| Desktop | `1440 × 900`, `1920 × 1080` | Expanded sidebar with workspace project tree, breadcrumbs, full 5-card KPI row, slide-over task drawer |
