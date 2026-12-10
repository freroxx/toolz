# Accessibility Statement for Toolz

This statement describes TalkBack support and known limits in Toolz. It makes no claim of certification under the Web Content Accessibility Guidelines (WCAG) or any other accessibility standard.

This statement covers using Toolz with assistive technology such as TalkBack, a screen reader built into Android. It is separate from the app's own optional Android Accessibility Services (Focus Flow, Caffeinate, PurgeShot, and Cleaner). Those services are automation features you grant in system Settings. See the Privileged access section of `PRIVACY.md`.

## What's Built In

- **Jetpack Compose Semantics**: Standard Material 3 buttons, switches, sliders, and navigation items report their role and state to TalkBack through Compose semantics. Compose semantics is the accessibility information a control provides, such as its name, role, and on or off state. A control that shows only an icon needs a `contentDescription`, which is the text label a screen reader reads for that control. Not every icon-only control in Toolz has one. If TalkBack reads an icon with no useful label, report the screen name using Feedback & Barrier Reports below.
- **Touch Targets**: Touch target sizes are measured in dp, a layout unit Android adjusts for screen density. Toolz does not meet a 48 dp minimum on every control. Some icon buttons are smaller than 48 dp. If a control is hard to tap, report it.
- **Font & Display Scaling**: Text sizes use `sp`, the unit that follows the Android font size setting. At large font sizes, text can clip on screens with fixed heights. Report clipped text using Feedback & Barrier Reports below.
- **Dark & Light Themes**: Toolz includes light and dark Material 3 color schemes and follows the system dark theme setting by default. Contrast varies by screen and theme. This statement does not claim a measured contrast ratio.
- **Right-to-Left Layouts**: The app declares `supportsRtl=true`, so Android can mirror layouts that use start and end alignment when the system language is right-to-left.

## Known Limitations

- **Camera & Sensor-Heavy Tools**: Color Picker, Magnifier, and Bubble Level depend on camera or sensor input. Their buttons and settings use the same Compose controls as the rest of the app. Live feedback, such as alignment in Bubble Level, is visual. Bubble Level shows X and Y values as text, but TalkBack does not announce each change as it happens.
- **Raw PDFs & Complex Waveforms**: Complex or untagged PDF documents render visually as pages; text extraction is available to help pull out plain text.

## Feedback & Barrier Reports

If you run into an accessibility barrier in any tool (e.g., missing TalkBack labels, text clipping at high font sizes, or contrast issues), please let me know:

- **Email**: `frerox.toolz@gmail.com` (subject: `[ACCESSIBILITY] Toolz`)
- **GitHub**: Open an issue labeled `accessibility` on [GitHub Issues](https://github.com/freroxx/toolz/issues)
