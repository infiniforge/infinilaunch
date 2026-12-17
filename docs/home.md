# Home, workspaces, widgets, and wallpaper

## Desktop workspaces

Each visible directory under `Internal storage/infini/launch/desktop/` is a
workspace. **Workspaces** in Home options opens the list and can create
another directory. Swipe left or right on open desktop space to cycle
through the list. The first and last workspace wrap around. Switches have
an immediate presentation hook for future InfiniFX effects.

Each workspace uses `.desktop.json` for grid settings, item bounds, margins,
layer order, Android widget IDs, and saved file-launcher placements. File launchers start in
one-cell slots. Home imports the previous widget layout from `infini/launch/workspaces/layout.json` when it first needs
its settings. Files, folders, and shortcuts directly inside a workspace
start in free one-cell positions. Folder resolves each tile's icon and label
with the same resource icon resolver used in its file browser. Icons and labels
scale to the cell. A loaded icon stays visible while Home checks it for updates.
While Home is visible, it watches the active workspace directory and refreshes
desktop items as files are added, changed, moved, or removed. A fresh listing
removes entries that no longer exist. Pressing Home again also rescans installed
applications and searches for higher-authority
icon sources while retaining the current icon until a better source is found.
Hold an item to show the grid, then
move your finger to drag the icon. Dropping it in a free cell snaps the
icon to that position. A link dragged from InfiniFolder into the workspace
uses the same half-cell placement increments as the launcher editor. While a file is dragged from an embedded or floating Folder window over the desktop, the full grid and dashed half-cell guides appear with the current drop slot highlighted. Existing links move between the Programs tree, dock,
and desktop when dragged through Home, including drops onto desktop folders or
embedded Folder widgets. Dropping an ordinary file or folder onto the dock
creates a dock `.iflink` and leaves the original where it is. Discovery counts app links anywhere
in the workspace tree, so moving one out of Programs does not create a
replacement in its old category. Dragging an item from ordinary storage onto
the desktop creates an `.iflink` there and leaves the source in place.
Dragging a desktop item to another desktop cell repositions it. Drops to other Folder destinations keep Folder's transfer
workflow. Hold and release a desktop item to open its menu, which includes
**Move to…**, **Copy to…**, and **Remove**.
**Remove** moves the item to `infini/launch/removed-desktop/<workspace>/`.
Open that directory in InfiniFolder and move the item back to restore it.
Removing a shortcut moves the link itself.

Tapping a desktop file launches its selected app directly with read access to
that file. Supported InfiniPlay game formats open in Play; books and other
registered companion formats open in their viewer. Folder-owned viewers open
the item directly without first showing the file browser. Folder shortcuts to
directories still open the floating file manager.

Long-press empty desktop space for Home options. **Browse** opens the
current workspace in InfiniFolder. Tapping a desktop folder or directory
shortcut opens InfiniFolder's floating browser. InfiniFolder uses its Android
display-over-other-apps permission for this window. **New folder** creates a
real directory and shows it on the workspace. Home rereads the directory when you return.
InfiniFolder lists desktop workspaces and their direct folders in its destination picker's
**Common locations**. Each workspace supports up to 256 desktop items.

## Current workspace

Home is transparent over the system wallpaper. The default workspace shows
the **Folder** widget at the lower right and the **Clock** at the top right
of the workspace grid. The grid fills the available widget area inside
Android's visible system bars, above the dock. Long-press anywhere on a
widget and release to enter desktop reorganization, which shows frozen previews
of every widget and launcher. Tap an item or use the previous/next controls to
select it, then drag its preview to move it. Dragging moves the item above
overlapping items. **Raise** and **Lower** change the selected item's layer by
one step. Item edge handles resize horizontally or vertically. During a move,
a highlighted box marks the snapped landing bounds. A breathing 3 dp line at
the left or right and top or bottom edge shows the active anchoring sides;
bumping an item into an edge switches that axis to anchor there. Light dashed
lines mark half-cell positions, and dragging snaps item positions to those
half-cell marks. Desktop icon drags show the same landing box and edge guides
while the icon follows the pointer. The slot guide leaves the embedded Folder
surface and Dock area clear while an item moves over them. **Margins** opens horizontal and vertical
sliders for the selected item, including launchers. They range from −20 to 20 dp and
update the editor preview live. Zero is flush, positive values inset the item,
and negative values extend it. Margins default to zero. The Folder widget’s **Properties** menu chooses its
directory. The original Programs widget defaults to the Programs root. Folder
browser widget presets can show Programs, Internal storage, Virtual root, or a
custom SAF directory. Each widget's descriptor entry stores
its root and custom URI with its placement and size; portrait and landscape
arrangements remain in the same workspace descriptor. Long-pressing an item in the embedded folder
view offers **Copy to desktop**, which creates a link and leaves the source in place. Dragging keeps its existing move behavior. Press **Save** to
apply layout edits. At zero margin, the launcher lays out each item against its
slot edges. Home reserves space for the visible status and navigation bars.
The workspace and dock fill the remaining area without extra edge margins.
InfiniLaunch gives hosted widgets their full measured size and their providers
control the layout inside that area. Overlapping items are saved
with their stacking order: the top item draws above the others and receives
touch interaction. Use the previous/next controls to select items, including a
fully covered item. **Save** commits the complete arrangement through
InfiniFolder in one step. The editor keeps the draft visible during the save and
allows a retry if saving fails. **Remove widget** removes the selected widget
from the draft, and **Save** commits that removal with the other changes.
**Cancel** or Back discards the entire draft. The dock keeps its separate
configuration. Workspace and Dock item long-press menus include **Change icon**
when the layout is unlocked; Dock actions ask to unlock first when needed.
Workspace widget and launcher bounds are fitted to the active grid when saved,
so an edge overshoot does not block the edit.

Long-press empty wallpaper for **Home options**. **Lock layout** prevents
InfiniLaunch from entering edit mode, changing slot size, adding widgets, or
dragging desktop items. The setting applies across workspaces. A locked item's
long-press asks before unlocking and entering edit mode. Normal taps and
launches continue to work. **Slot width (dp)** sets the preferred width of a
square slot. Its global default is 64 dp, so a 384 dp usable width gives six
columns on phones and wider tablets fit more. Both column and row counts round
up from the square-slot guide, then the cells stretch across the full usable
width and height. This keeps the cells close to square in either orientation.
Pinch with two fingers on the main workspace to change the slot width: the
full grid and dashed half-cell guides appear while items reposition and resize
live. Releasing saves that DP guide for
the current orientation. Portrait and landscape keep separate values; a new
orientation starts with the 64 dp default or the saved base value. Each
orientation stores its guide, grid, and item bounds in the same `.desktop.json`.
On first rotation, InfiniLaunch projects each item to a similar relative
position and resizes it to fit the new grid; later edits remain independent for
that orientation. Items stay on the grid, and overlaps retain
their stacking order. Saved positions that fall outside the current grid are
clamped to the nearest edge in memory, and oversized widgets shrink to fit.
This recovery does not rewrite the descriptor unless the user saves an edit. A
small area can compact widgets to keep their minimum sizes visible.

Placement numbers in `.desktop.json` use slot units. Positive positions count
from the left or top; negative positions count back from the right or bottom.
Fractional parts are fractions of a slot, and the editor moves and resizes items
in half-slot increments. Width and height are at least half a slot and are
clamped to the active grid. For example, column `0`, row `-1`, width `1`, and
height `1` spans the full width of the bottom slot row. In a six-column,
ten-row grid, column `3`, row `5`, width `3`, and height `5` fills the
bottom-right quadrant.

The top-right **Clock** slot uses Android's widget host for a compatible system
Clock widget. If Android requires binding consent, the slot displays the
system time. Tap the time to request the widget. Android owns the binding and
the shared workspace records its ID and provider.

The bottom dock is a separate embedded InfiniFolder view of
`Internal storage/infini/launch/dock`. New docks get up to five app links:
Phone, Browser, Email, Messages, and Camera where available. Settings and
InfiniFolder can fill missing roles. Link filenames are numbered in dock order;
the visible label and icon come from each link's metadata. Long-press a dock
item to open dock settings. The dialog controls dock height, background color and opacity, plus border color, opacity and width. **Apply** saves and refreshes the dock while leaving settings open;
**Save** applies and closes it. The dialog shows how many slots fit before horizontal scrolling. Slot width is
a DP guide stored in the dock descriptor, and capacity updates with the usable
screen width. Its default is 72 dp, slightly wider than the 64 dp workspace
slots. It also lets you move the selected
item earlier or later, or remove it. Removal moves it to
`infini/launch/removed-dock/` for recovery. Dragging between the dock
and a desktop workspace always moves the existing item without a copy/move
prompt. Dropping a link onto the dock moves that link and inserts it at the
drop position, animating the other items to make room. Dropping an ordinary
file or folder creates a dock link at that position and leaves the source in
place. While a non-link is over the dock, its drag preview shows a LINK badge;
the badge clears when it leaves the dock. InfiniFolder's normal Pin board
remains a separate interface with the same animated insertion feedback. About
four or five slots fit at normal phone widths, wider views fit more, and extra
items scroll left to right.
**Add to desktop** creates a shortcut to the resolved folder. Opening a folder
shortcut from the desktop, dock, or an embedded Folder widget opens a floating
window at its destination. The InfiniFolder app icon opens a floating Virtual
root, and **Browse workspace** opens the workspace in a floating window. If
overlay access is missing, InfiniFolder prompts for permission. Expand opens the
currently displayed folder in the full InfiniFolder interface.

Other desktop app links launch the package entry point from their direct
`apps://package/<package>` target. A link to an app that is no longer installed
is shown at 50% alpha and remains available to open the installer prompt. Other dock entries are resolved by Folder and passed to the visible Home
activity to open them. Drag and transfer completion callbacks use the documented
`com.infiniforge.launch.HomeCallbacks` Binder protocol, independent of either
app's class loader.

Folder creates new dock presentation files with category icons enabled. A folder
shortcut in the dock uses that dock setting while retaining its destination's
name and icon identity, including after cached redraws. Folder's directory
configuration editor can switch the dock back to folder artwork. Existing custom
presentation files and explicit choices are preserved.

The dock omits shortcut/link arrow badges. Folder also omits these badges in
its Pin board strip and Pin board listing; these surfaces already present their
contents as launchers. Shortcut targets and tap behavior stay the same.

### Pinned shortcuts

When InfiniLaunch is the default Home, a valid Android shortcut pin request
uses the publisher's icon and label and places a real `.iflink` in the current
workspace. A pin from InfiniFolder can carry a Folder document reference in its
extras. Folder saves the actual file or directory target. For other publishers,
the link uses `apps://package/<package>` to open the app's entry point.
The pin handler runs without a window or a second prompt. Use **Remove** in
the desktop menu to move the link out of the workspace.
[Android pin request contract](https://developer.android.com/reference/android/content/pm/LauncherApps.PinItemRequest)

### Embedded backgrounds

The embedded Folder view uses a 20% tint over the wallpaper by default and a
pale-blue 1 dp border at 50% opacity. The dock defaults to a Plum tint at 30%
opacity, 100 dp height, and the same 50% border. Long-press the dock to change
its appearance. InfiniFolder's **Floating and embedded defaults** setting
changes the app-wide window appearance and sort defaults; a directory's
`.folder.xml` overrides only the properties it defines.
Android 12 and later blur the wallpaper within those panes when compositor
blur is available. On other devices or when Android disables blur, they use
the same tint over the unblurred wallpaper.
The dock's `.folder.xml` stores its appearance and layout. `dockHeightDp`
controls the dock band from 56 to 200 dp and defaults to 100. `backgroundColor`
accepts Android color values (omit it to use the wallpaper theme), and
`backgroundAlpha` ranges from `0` for a clear tint to `1` for opaque. The file
also supports `borderColor`, `borderAlpha`, and `borderWidthDp` (0 through 8 dp).
`slotWidthDp` is the slot-width guide (32–192 dp; defaults to 72 dp), and
capacity is derived from the available width. Extra entries scroll
horizontally. The descriptor stores a DP value rather than an icon count.

```xml
<folder version="1" layout="horizontal" slotWidthDp="72" dockHeightDp="100" backgroundColor="#FF42243D" backgroundAlpha="0.30" borderColor="#FFBAD8E4" borderAlpha="0.50" borderWidthDp="1" animateMoves="true"/>
```

For the regular embedded browser, use `layout="vertical"` or omit the
layout attribute. Folder reloads the file when the embedded directory refreshes.

## Further workspace features

The ordinary app icon and Android's Home entry point open the same workspace
experience. Offer the Home role through Android's consent flow and give the
user a way to return to Android's Home settings. Programs opens the embedded
InfiniFolder browser at the shared Programs root. The widget lists items
alphabetically by their visible names, including app shortcut labels.
Pressing Android Home from InfiniLaunch returns the Programs viewer to its
configured root and checks for installed apps. The default root is Programs.
Resource links use Folder's public opening workflow. Android's launcher shortcut
host API supplies the publisher-provided icon during the pin request; the saved
link points directly to the app package URI.

Future work includes user-defined workspace ordering and placing additional
item types on their grids. The host stores item identities, bounds, and
references in each workspace's settings. Store a widget binding ID with its
provider identity. Store a browser panel's configured root as an authoritative
Folder URI. Pinned Android shortcut requests are stored as `.iflink` files with
the direct `apps://package/<package>` URI; the package URI remains the launch
target if the link moves.
Empty layout state can show Programs as a starting action once Folder is
available.

A missing link, revoked widget binding, or inaccessible folder leaves an
item the user can repair or remove. A declined or cancelled operation keeps
the previous layout. Existing layout records survive loss of the default Home
role or temporary Folder access. Persist layout changes only when the shared
file can be updated successfully.

Display Android's current system wallpaper behind the launcher workspace.
Home's wallpaper controls can open Android's standard wallpaper settings or
preview. Any file that InfiniLaunch selects for wallpaper comes through
InfiniFolder.

## Third-party Android widgets

From **Home options**, choose **Add widget**. The chooser groups widgets by
app and shows each app's icon. Open an app to see its widget previews or
icons. InfiniLaunch finds a free position and opens Android's binding or
provider configuration prompt when required. Built-in Programs and Clock
appear under InfiniLaunch when removed. Long-press the widget itself to open
the grid editor. The Clock and added app widgets use Android's
`AppWidgetHost`. The grid, bindings, and placements are saved in the shared
workspace file.
Release allocated IDs if placement is cancelled or cannot be saved. When
removing a placed widget, commit the layout change before releasing its ID.
Reconcile stale and unreferenced host IDs against a successfully read layout;
an unreadable layout is not evidence that widget IDs are unused. Forward
size changes to the provider and tie host listening to the Home lifecycle.

Android owns the actual bindings. If a layout is copied to another device or
a binding becomes invalid, show the widget's saved position with an action to
bind it again. Handle Android shortcuts separately from widget placement.

## Interactive File Browser item

The **Programs** widget is the built-in File Browser item. The widget chooser
can restore it. Choosing other roots through InfiniFolder is planned.
`EmbeddedFileBrowser` keeps the panel at its configured root. Folder forwards
a hold inside the embedded surface to the launcher's workspace editor. Folder draws the content and owns navigation, menus,
file actions, and session snapshots. InfiniLaunch supplies the slot and
manages its size, visibility, and error state.

The full interactive browser is a custom workspace item. Android's
`RemoteViews` cannot distribute the embedded custom view as a standard widget
for other launchers. Open sessions only for visible panels, release them when
detached, and respect Folder's session limits. If a panel is unavailable, show
a status and a retry action. Test dragging and resizing outside the hosted
surface as well as taps, scrolling, and Back inside it.

## InfiniCanvas live wallpaper

Ship a system-selectable Android `WallpaperService`. In its configuration
flow, select a still image or animation using the Folder-only libinfiniselect
path and show a preview. Confirming a working source writes its authoritative
reference in `wallpaper/source.iflink`. If selection, resolution, or decoding
fails, preserve the previously selected source. Use Android's wallpaper
preview or selection flow to apply it.

Use libinfinicanvas's viewer decode and playback APIs for all the formats and
subsets the pinned library can render. Support its still bitmap, native animated
drawable, frame renderer, and indexed palette cycling paths. Examples include
GIF, animated WebP, APNG, FLI/FLC, MNG, supported ORA composites, `.icanim`, and
cycling IFF. SVG/SVGZ is still artwork in the current Canvas library. Platform
codecs and Canvas's decoder budgets determine what a particular file can play.
The service owns the presentation and timing; format parsing stays in Canvas.

On service restart or a new preview, resolve the saved source through Folder
again and open the currently granted resource. Decode and render at the
required surface size within Canvas's bounds. Drive animation while the
surface exists and is visible, pause on hide, and release resources when the
surface or engine goes away. Keep preview and running engine state separate.
If the source becomes unavailable, show an interim background and keep its
reference so playback can resume when access returns.

## References

- [Android Home role](https://developer.android.com/reference/android/app/role/RoleManager)
- [Android widget host](https://developer.android.com/develop/ui/views/appwidgets/host)
- [Android widget layout constraints](https://developer.android.com/develop/ui/views/appwidgets)
- [Android wallpaper engine](https://developer.android.com/reference/android/service/wallpaper/WallpaperService.Engine)
- [InfiniCanvas decode and playback APIs](https://github.com/infiniforge/libinfinicanvas#full-image-viewer-composition)
- [InfiniSelect embedded browser](https://github.com/infiniforge/libinfiniselect/blob/main/docs/embedded-browser.md)
