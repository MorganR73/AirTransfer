# AirTransfer UI update

## Home redesign
- Reworked the Home screen hierarchy into a compact intro, prominent Gesture Transfer panel, two independent statistic cards, and compact recent-transfer section.
- Kept the existing Home content and all existing callbacks/data sources.
- Added subtle state transitions, an active-state pulse, and a small spring response for statistic updates.
- Replaced the Home power control with a solid, high-contrast status color treatment and press feedback.
- Simplified the bottom navigation into a flatter bar with a slim active indicator.
- Refined the shared light/dark base colors toward a clean blue/cyan flat palette.

## Scope
Only React Native presentation files were changed: `HomeScreen.tsx`, `PowerButton.tsx`, `TabBar.tsx`, `theme.ts`, and `Background.tsx`.
Native transfer, Nearby Connections, gesture recognition, permissions, persistence, and transfer workflows were not modified.

## Verification
The project dependencies were not installed in this environment, so an Android build and runtime verification could not be performed here. Run `npm install` and `npm run android` in the project directory to verify on-device.


## Floating AirTransfer bubble
- Replaced the circular `AT` text bubble with a rounded-square AirTransfer symbol.
- The symbol uses a minimal device-frame and upward transfer-arrow motif inspired by AirPlay.
- Updated the inactive/active bubble colors to the blue/cyan palette.
- Preserved the bubble tap, drag, active-state, pending-link border, and overlay behavior.
- The cancel control and all transfer/pairing logic were left unchanged.
