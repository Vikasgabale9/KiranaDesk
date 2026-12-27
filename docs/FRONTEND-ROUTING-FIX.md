# Frontend sidebar blank-page fix

## Root cause
`App.jsx` routed Sales, Customers, Suppliers, Expenses, Cashbook, Inventory, Reports
and Business Insights to `<DataPage page={page}/>` but the `DataPage` component
definition was missing. React therefore attempted to render an undefined component
when any of those sidebar items was selected, producing a blank page/runtime error.

The component was accidentally removed during the previous Products & stock UI
replacement. The backend was not the cause of the blank screen.

## Fix
- Restored `DataPage` using the existing `pages` request configuration.
- Preserved each section's existing API paths and response rendering behavior.
- Added request-level error rendering and a refresh action.
- Added an unknown-page fallback instead of an undefined component crash.
- Added the missing `Layers` icon import for the Categories tab.

## Verification
JSX transpile parsing and static route/component checks are run for this package.
A browser runtime test and full Vite production build require installing frontend
dependencies and running the application against the user's backend.
