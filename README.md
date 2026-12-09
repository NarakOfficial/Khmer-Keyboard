# Khmer Easy Keyboard (Android One UI Flick IME)

**Khmer Easy Keyboard (v1.2)** is a native Android Input Method Editor (IME) written in Kotlin with Samsung One UI key styling.
- **Compatibility**: Android 10+ (`minSdk 29` to `targetSdk 34` / `compileSdk 34`).

## Gestures & Features (v1.2)
- **Exact KH & EN Layouts**: 10-column Khmer layout (`០`/`៊`) + 10-column English layout with Number Row.
- **Tap / Flick Down**: Tap for top character, flick down for bottom character.
- **Swipe Spacebar Left / Right**: Instant language switch (`ខ្មែរ` ↔ `ENGLISH`).
- **Swipe Across Keyboard Surface**: Drag left across the keyboard to delete one character per swipe.
- **Double-Tap Spacebar Fast**: Saves the last typed word into your personal dictionary (`SharedPreferences`).
- **English Dictionary**: Built-in English word suggestions from a compact + 125,000+ word dictionary.
- **Auto-Return Home Layer**: Closing the keyboard while in Symbols or Emoji automatically returns to the main letter layer on reopen.
- **Keyboard Sound Selection (`សំឡេង`)**: Choose between **iOS (iPhone)**, **One UI 7+**, **Gboard**, and **System** key sounds with Key Sound & Vibration toggles inside.
- **3 Keyboard Modes (`ទម្រង់`)**: Switch between **Standard Keyboard** (5-row tap layout + Shift + 1/2 & 2/2 Symbols), **Gesture Keyboard** (dual-character flick), and **Floating Keyboard** (drag bottom handle, 4-corner resize, Samsung One UI animations).
- **In-Place Updates**: Bundles a fixed `app/debug.keystore` so every APK build keeps the exact same signing certificate without relying on cache.
- **Customizable Settings (`⚙`)**: Equal-sized tabs (`Clipboard`, `រក្សាទុក`, `សំឡេង`, `ទំហំ`, `ទម្រង់`) with Height, Key Corner Radius, and Key Text Size sliders.
