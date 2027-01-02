# Adding vector drawable icons

Annapurna uses Material-style 24dp vector drawables for its in-app icons.
Keep new icons consistent with the existing resources in
[app/src/main/res/drawable/](../app/src/main/res/drawable/) rather than using
platform-provided bitmap icons or importing large raster assets.

## Create a drawable

1. Look for an existing icon with the same meaning before adding another one.
2. In Android Studio, right-click `app/src/main/res/drawable` and select
   **New > Vector Asset**. Choose an appropriate Material icon or import a
   compatible SVG. Check the imported asset's license.
3. Use a descriptive lowercase resource name, such as `ic_confirm.xml`.
   Set the width and height to 24dp and the viewport to 24 by 24.
4. Keep the vector simple. Remove unused groups and paths, and avoid embedding
   bitmap data. Save the XML in UTF-8.

Each vector drawable must be at most **15 KB (15,360 bytes)**. The repository's
size audit measures the XML file in bytes, not the dimensions of the icon.
Simplify excessive path data rather than reducing the 24dp display size.

## Apply Spice Theme colors

Use the active theme's color roles instead of fixed brand hex colors for
ordinary monochrome UI icons.

- `?attr/colorPrimary`: use for an emphasized or selected action on a suitable
  surface.
- `?attr/colorOnSurface`: use for a neutral icon displayed on a surface.

For example, a neutral confirmation icon can be defined as follows:

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="?attr/colorOnSurface">
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M9,16.17L4.83,12L3.41,13.41L9,19L21,7L19.59,5.59Z" />
</vector>
```

The viewport defines the coordinates used by `pathData`; the width and height
define the intrinsic display size. The opaque fill supplies the shape, while
the tint supplies the visible theme color. To emphasize the same shape, use
`android:tint="?attr/colorPrimary"` instead when appropriate.

Alternatively, a reusable monochrome drawable may omit its own tint and
receive a theme-aware tint from its consuming view (for example,
`app:tint="?attr/colorOnSurface"` on an AppCompatImageView). Follow the
surrounding layout's tint convention; avoid applying conflicting tints.
See the existing [ic_add.xml](../app/src/main/res/drawable/ic_add.xml) for an
example of a 24dp vector with an opaque fill.

Preview the icon in light and dark appearance across the Kesar, Tulsi, Mitti,
Masala and Haldi Spice Themes. Check contrast on the actual background,
including selected and disabled states where relevant. If the icon is the
only label for an action, give its consuming control a localized content
description; decorative icons should not introduce redundant announcements.

## Validate before a pull request

From the repository root, run:

```bash
python scripts/check_vector_asset_size.py
python scripts/validate_vector_tints.py
python scripts/check_markdown_links.py
python scripts/run_all_audits.py
./gradlew testDebugUnitTest lintDebug assembleDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`. Check the audit output
for warnings as well as errors, since the vector audit scripts report
problems in their output. See [CONTRIBUTING.md](../CONTRIBUTING.md) and the
[developer setup guide](developer_setup.md) for the full verification process.

Before submitting:

- [ ] The resource name and location follow existing conventions.
- [ ] Width, height and viewport are 24dp / 24 units respectively.
- [ ] The XML is valid and no larger than 15,360 bytes.
- [ ] Theme tints are appropriate and the icon remains legible in light and dark mode.
- [ ] Size and tint audits, required project checks and lint complete without warnings.
- [ ] The change contains only the relevant icon and any necessary references.
