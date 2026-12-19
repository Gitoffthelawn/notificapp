# ADR 007 – Navigation3 with Custom Navigator

## Status
Accepted

## Context
The app needs type-safe navigation with programmatic control over the back stack (tab switching, clearing to a start destination, ViewModel-initiated navigation, external intents) and a model that fits Compose.

## Decision
Use AndroidX Navigation3 with a thin custom navigation layer in `core/ui/navigation/`:

| Component | Role |
|-----------|------|
| `Screen` | Sealed class of `@Serializable` routes implementing `NavKey` (for example `Screen.Home`, `Screen.Inbox(...)`, `Screen.RuleEditor(...)`) |
| `Routes` | Factory for building routes; call sites use it instead of constructing `Screen.X(...)` inline |
| `NavigationState` | Back stack held in `rememberNavBackStack(startRoute)`, so it survives configuration changes |
| `Navigator` | Back stack operations: `navigate(route, navOptions)`, `goBack()`, `popBackStack(screenClass, inclusive)`, `popToRoot()`, `clearAndNavigate(route)` |
| `NavOptions` | `clearStack()`, `popUpTo(screenClass)`, `popUpToInclusive`, `launchSingleTop` |
| `NavigationHandler` | `@Singleton` that lets ViewModels request `Navigate` / `GoBack` / `ClearAndNavigate` through a buffered `Channel`; `MainActivity` collects it while STARTED |
| `MainBottomNav` | Bottom navigation; tab switches use `navOptions { clearStack() }` so the stack does not accumulate |

System Back on a non-Home root tab returns to Home; Back on Home follows the system default.
Pushed screens and screen-owned overlays or selection modes handle Back before the root tab does.

`MainActivity` renders a `NavDisplay` over the back stack with an `entryProvider` mapping every `Screen` to its composable.

**Effect handling:**
- Sub-flows that belong to one screen (bottom sheets, dialogs) are handled inside that screen from its `UiEffect`s (collected with `CollectOneOffEffects`), not routed through the parent.
- When a parent must coordinate, a screen exposes specific named callbacks (`onBackClicked`, `onShowSuccess(message)`), never a generic `onNavigate(UiEffect)`.
- Full-screen transitions initiated by a ViewModel go through `NavigationHandler`.

See `docs/guides/navigation-guide.md` for the step-by-step wiring.

## Consequences

**Positive:**
- Type-safe routes and full back stack visibility.
- Navigation logic is testable outside composables.
- Screens are self-contained; the parent only wires specific callbacks.
- Commands sent while no collector is attached are buffered, not dropped.

**Negative:**
- Navigation3 is a newer API with less community documentation.
- The custom `Navigator` is code to maintain as Navigation3 evolves.
- Contributors must know when to handle an effect internally versus through a callback or `NavigationHandler`.
