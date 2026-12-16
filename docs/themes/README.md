# Theme studio

<p align="center">
  <img src="home.png" width="30%" alt="Dusk Home with an extra Diagnostics shortcut">
  <img src="studio.png" width="30%" alt="Theme studio with a shared background">
  <img src="picker.png" width="30%" alt="Local image, font and music targets">
</p>

Open **Settings → Theme studio**. Choose a destination under **Customize**, then select a file. Images use a center crop. Per-page images override **All pages**, which overrides the existing light and dark wallpapers. Remove a selection to reveal the previous layer. A custom font overrides the built-in font menu until removed.

Use a still image, animated GIF or animated WebP (up to 24 MiB), a TTF or OTF font (12 MiB), or an Android-compatible music file (48 MiB). ForkAlloy keeps private copies. Select **Play while open** to start music. Playback pauses when the activity loses focus.

## Try a theme

Choose Dark and import [dusk.json](dusk.json) with **Import JSON**. Change a value under **Edit JSON** and tap **Apply**. **Reset JSON** restores the built-in style and removes custom widgets. Media selections stay on the device. **Export JSON** shares styling and widgets only. Recipients choose their own files.

## Version 1

Only `version` is required. Keep files within 32,768 characters. Colors use `#RRGGBB`. An explicitly selected accent in Settings takes priority over the JSON accent. The manager adjusts incompatible tint brightness when switching modes and keeps page overlays at or above 32% opacity in Dark and 58% in Light for readability.

| Field | Accepted values |
| --- | --- |
| `accent`, `text` | Highlight and foreground colors. Check contrast in both modes. |
| `diffusion`, `volume` | Numbers from 0 to 1. Blur also needs Glass blur enabled and a performance mode that supports it. |
| `loop` | Boolean for music playback |
| `surfaces` | Named overrides below |
| `widgets` | Up to 12 Home rows, each with a title (1–72 characters), optional subtitle (up to 160 characters) and optional action |

Pages are `home`, `apps`, `settings`, `detail` and `about`. Set `color` and `opacity` to tint an image. A page color alone is opaque. The `dock` accepts color and opacity.

Use `card` for shared panel styling. Override individual panels with `hero`, `installed`, `patches`, `system`, `widget` `app:<package.name>` or `patch:<patch name>`. Panels accept color, opacity and `radius` (0–42 dp). Pages and panels accept `image`, a local slot name such as `background`, `hero` or any page name. For example, set `"installed": {"image": "home", "opacity": 0.45}` after choosing an image for Home.

Widget actions are `apps`, `wallpaper`, `diagnostics`, `about`, `theme` and `refresh`. Omit the action for a text note. Themes cannot run scripts, read arbitrary file paths, or modify patch settings.
