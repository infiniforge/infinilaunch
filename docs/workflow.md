# InfiniLaunch implementation workflow

The first Programs flow is implemented across InfiniLaunch and InfiniFolder.
On Termux, InfiniLaunch's standalone `./build.sh` and InfiniFolder's arm64
`:app:assembleDebug` both produced debug APKs. The device acceptance steps
below are still pending.

## 1. Standalone shell and the first shared Programs flow

1. Create the standalone Android project in this repository with the Gradle
   wrapper, its own application ID, the ordinary app entry point, and the Home
   activity. Document how to build and install the debug APK from a fresh
   checkout. Use Android 11 as the minimum and set the target SDK against the
   supported toolchain when scaffolding.
2. Pin libinfiniselect and any direct shared dependencies. Verify the namespace
   mapping with the actual application ID on the integration build.
3. Implement the public Programs provider in InfiniFolder and call it through
   the app-specific Android contract. Reuse the installed package APIs,
   classification rules, app links, and libinfiniselect browser. See
   [the architecture](architecture.md#provider-contracts).
4. Open Programs in the shared tree and attach the embedded browser. Implement
   startup reconciliation, install event scheduling, the shared checkpoint, and
   location notifications. Surface Folder unavailability in the shell.

**Milestone demo:** Start InfiniLaunch and see the existing apps seed silently.
Install another app. See its category in a single notification, launch it from
Programs, move or rename its actual link in InfiniFolder, then reopen
InfiniLaunch and verify that the link stays in its new location.

## 2. Workspace layout and widget hosting

The transparent workspace, DP-guided grid, per-orientation arrangements,
combined desktop reorganization editor, shared dock, system Clock, app-grouped
widget chooser, and pinned shortcut flow are implemented. The editor can select
and reposition any widget or launcher, allows overlap, and saves all placements
that fit the active grid.
Named desktop workspaces, directory launchers, and cyclic swipes are
implemented. The remaining workspace steps cover configurable roots for
additional browser instances and future transition rendering.

1. Add workspace pages and persist layout through the shared file contract.
2. Support Android Home role transitions, pinned app and resource links, and
   system wallpaper.
3. Host and configure third-party Android widgets. Add the InfiniFolder File
   Browser item to the same grid. Connect binding, browser surface, and
   workspace visibility to the appropriate lifecycle.

**Milestone demo:** Arrange and resize a third-party widget and two browser
panels pointing to different directories. Restart Home. Confirm that the
positions, bindings, and directory roots are restored.

## 3. InfiniCanvas wallpaper

1. Pin libinfinicanvas and its declared dependency closure in InfiniLaunch.
2. Add Folder-only source selection, preview, and the shared wallpaper link.
3. Integrate the Android wallpaper engine with Canvas still and animated
   renderers. Confirm the supported limits against the pinned Canvas build.
   Add reusable decoder or frame API changes in libinfinicanvas if needed.

**Milestone demo:** Apply a still image and an animation from InfiniFolder
through Android's wallpaper picker. Restart the engine and confirm that it
reopens the chosen source. Hide Home and verify playback pauses.

## Repository handoffs

| Repository | Planned work |
| --- | --- |
| InfiniLaunch | Standalone app, package callback and worker, Home layout, widget slots, wallpaper service, integration docs, and dependency pins. |
| InfiniFolder | Scoped install inventory, recursive ensure-link and metadata operations, plus public browser/open behavior needed by the launcher. |
| libinfiniselect | Reuse the existing embedded browser. Add reusable Folder-only selection and panel support when later features need it. |
| libinfinicore | Reuse existing app URI and category helpers. Change their public API only if compatibility requires it. |
| libinfinicanvas | Reuse decode and playback APIs. Add only missing reusable rendering behavior in this library. |

Develop and review each change in its owning repository. Inspect the exact
public contract and revision before updating an app dependency pin. Version
protocol changes separately from library releases. Keep SDK and build
prerequisites in the buildable project README. Update the generated ecosystem
inventory through the central manifest when app status or contracts change.

## Acceptance checklist

These checks define release evidence. They are pending.

- **Build and entry points:** Build in a fresh InfiniLaunch checkout without an
  InfiniFolder checkout or suite directory. Install on the minimum supported
  Android release and a current release. Open from its icon, select it as Home,
  launch an app, return with Home, and switch back to another Home app.
- **Real Programs tree:** Seed visible packages into category directories. Open
  a generated link in both InfiniFolder and the embedded Folder view. Check a
  user-installed package without a launch activity. Refresh with Android
  Settings and preinstalled apps such as Gmail and Chrome, including one
  updated through Play. Check that each gets one working link and that
  unclassified preinstalled apps appear in System. Check that the refresh skips
  system packages without a launcher activity and creates no install notice
  for preinstalled apps. Rename, move, and duplicate links, including a move
  into a nested custom category. Add ordinary files and directory links.
  Inspect the actual tree after another pass. Verify that removing the last
  installed app link restores it quietly and that uninstalling does not erase
  it.
- **Background sync:** Open a nested folder in Programs and press Android
  Home. Verify that the viewer returns to Programs and checks for installed
  apps. Install one app, then several in quick succession.
  Check that Home shows the scan indicator during the pass and that users can
  open existing Programs and dock links while it is active. Check the
  notification names and actual folders. Verify updates do not
  notify. Stop the launcher process, install an app, and confirm the next
  startup catches up. Check notification denial, interruption around a
  checkpoint, and a concurrent move during reconciliation.
- **Unavailable data:** Exercise missing or incompatible Folder, revoked
  storage access, an unreadable Programs subtree, and a malformed metadata
  file. Confirm that existing files are preserved, the shell explains the
  issue, no alternate picker or private store is created, and data access can
  resume after recovery.
- **Workspaces and widgets:** Exercise binding and cancellation, provider
  configuration, removal, role changes, restart, and rotation. Check that the
  64 dp default slot width stays constant across phone and tablet; a 384 dp
  usable width produces six columns. Pinch on the main workspace and confirm
  the grid appears while icons and widgets reposition and resize live. Verify
  that releasing stores the new DP guide for that orientation only, preserving
  the other orientation's value. Column and row counts round up from the
  square-slot guide and recalculate for each orientation. Verify both axes fill
  the workspace's full width and height above the dock. Place application
  widgets against the top, left, and right edges and set both margins to zero.
  Check that their host bounds meet the slot edges before and after a provider
  update, and check that a positive margin still insets the selected widget.
  Repeat in portrait and landscape with the status and navigation bars visible,
  then with navigation hidden. Verify that only visible bars take up space.
  Move an item beyond the edge in one orientation, rotate, and confirm it is
  projected onto the other grid with a similar relative position and resized bounds. Confirm both arrangements
  persist together in the same `.desktop.json`. Check that orientation-specific
  moves and resizes survive reopening Home and that a failed save keeps the
  draft visible. Check frozen previews
  for an Android widget and Programs, including the selected preview's tint. Check the Programs and dock tint
  with Android window blur enabled and disabled. Test
  multiple browser panels, locked roots, scrolling, Back, surface recreation,
  and Folder process loss. Create two workspace directories, copy a file and
  a shortcut, move their desktop launchers, and swipe through both directions.
  Pin an Android shortcut and verify its `.iflink` stores the direct package URI and opens the app entry point.
  Test Browse, New folder, a stationary hold, a drag to a free cell, and
  moving and copying a file and a directory into a desktop folder.
  In desktop reorganization, overlap a widget and launcher, use selection
  controls to reach both items, then save and reopen to confirm overlaps and
  layer order are preserved. Verify Cancel discards the complete draft and Save
  restores the full arrangement after reopening Home.
- **Wallpaper:** Cover a static image, a native animated drawable, a Canvas
  frame animation, and IFF palette cycling. Verify animation timing, restart,
  preview isolation, source-access loss, resource release, and visibility
  pauses on a handset.
