# GUI — Design System & Implementation Guide

JavaFX desktop GUI for A.L.I.C.E. Aesthetic: "modern-classic" — Windows 95 spirit (beveled borders, inset fields, group boxes) with crisp Segoe UI typography and an orange accent. White/grey palette, not dark mode.

Source mockups: `A.L.I.C.E. — JavaFX GUI Mockups (Print).pdf` and the Claude Design handoff bundle. Both define the same screens; the HTML/CSS/JSX bundle has pixel-level detail.

---

## Screens Overview

The current application has 16 active screens. Every active FXML/controller pair is
wired into navigation and backed by the service/API layer where it needs remote
data. `wallet_generation.fxml` also loads successfully, but it is dormant legacy:
wallet generation and backup now happen inside the three-step registration screen.

| Screen | FXML / controller | Access and implemented behavior | Status |
|---|---|---|---|
| Login | `login.fxml` / `LoginController` | Username/password login, remembered username, role-based dashboard routing | Active |
| Register | `register.fxml` / `RegisterController` | SENDER/COURIER/RECEIVER self-registration, wallet display, encrypted local storage and manual backup | Active |
| Admin Dashboard | `admin_dashboard.fxml` / `AdminDashboardController` | Live global metrics, ledger activity, chain tip and operations navigation | Active |
| Sender Dashboard | `sender_dashboard.fxml` / `SenderDashboardController` | Live sender metrics, recent shipments and drill-down actions | Active |
| Courier Dashboard | `courier_dashboard.fxml` / `CourierDashboardController` | Held packages, global CREATED pickups, custody and damage actions | Active |
| Receiver Dashboard | `receiver_dashboard.fxml` / `ReceiverDashboardController` | Incoming packages, damage-first action and final delivery action | Active |
| Directory | `directory.fxml` / `DirectoryController` | User search/filter/export; ADMIN role/status management; recipient hand-off | Active |
| Profile | `profile.fxml` / `ProfileController` | Identity, live role statistics, account metadata and signing-key loading | Active |
| Initiate Shipment | `initiate_shipment.fxml` / `ShipmentController` | Active RECEIVER/ADMIN picker, local signing and API submission | Active |
| Accept Custody | `accept_custody.fxml` / `CustodyController` | Eligible context lookup, local signing and custody transfer | Active |
| Confirm Delivery | `confirm_delivery.fxml` / `ConfirmDeliveryController` | Intended-receiver/state validation, optional damage-first flow and final signing | Active |
| Report Damage | `report_damage.fxml` / `ReportDamageController` | Signed damage report for an eligible holder/intended receiver | Active |
| Track Asset | `track_asset.fxml` / `TrackAssetController` | Authorized live status lookup and contextual actions | Active |
| Audit Trail | `audit_trail.fxml` / `AuditTrailController` | Authorized ledger history with track/custody/damage hand-offs | Active |
| My Shipments | `my_shipments.fxml` / `MyShipmentsController` | Complete sender list, filtering and drill-down actions | Active |
| Integrity Check | `integrity_check.fxml` / `IntegrityCheckController` | ADMIN check execution, persisted history and CSV export | Active |
| Wallet Generation | `wallet_generation.fxml` / `WalletGenerationController` | Superseded by registration; not linked from active navigation | Dormant legacy |

The login screen is compact and has no sidebar. Registration uses a stepper panel;
the authenticated workspaces use the shared full-size chrome and role-aware sidebar.

---

## Colour Palette

Defined as JavaFX looked-up colours in `.root` of `styles.css`. Use these tokens everywhere — never hard-code a hex value in FXML or a controller.

| Token | Hex | Use |
|---|---|---|
| `-alice-bg` | `#f3f3f0` | Page/content background |
| `-alice-panel` | `#ffffff` | Card, group box, table fill |
| `-alice-panel-2` | `#fafaf7` | Sunken panel fill |
| `-alice-chrome` | `#e8e6e0` | Toolbar, status bar, menu bar |
| `-alice-chrome-2` | `#dcd9d1` | Darker chrome variant |
| `-alice-line` | `#c9c5bb` | Borders, table rules |
| `-alice-line-soft` | `#e2dfd6` | Light separator |
| `-alice-ink` | `#1a1a17` | Primary text |
| `-alice-ink-2` | `#3d3a33` | Secondary text, field labels |
| `-alice-muted` | `#6b675e` | Placeholder, captions |
| `-alice-accent` | `#e2691c` | Orange — primary accent |
| `-alice-accent-hi` | `#f57f2c` | Lighter accent (gradient top) |
| `-alice-accent-lo` | `#b65111` | Darker accent (gradient bottom, links) |
| `-alice-accent-soft` | `#fbeadb` | Accent tint (selected rows, active nav) |
| `-alice-good` | `#2f7a3d` | Green — success, connected |
| `-alice-warn` | `#b87600` | Yellow — warnings, flagged |
| `-alice-bad` | `#b3261e` | Red — errors, tampering |

### Typography

| Use | Family | Size |
|---|---|---|
| Body text | Segoe UI / Tahoma | 13 px |
| Field labels | Segoe UI | 12 px |
| Buttons | Segoe UI | 12.5 px |
| Status bar | Segoe UI | 11.5 px |
| Group titles | Segoe UI Bold | 11.5 px |
| Monospace (hashes, keys) | Cascadia Mono / Consolas | 11.5 px |
| Branding title | Segoe UI Bold | 18 px |

---

## Bevel Technique

The core visual trick is the Win95-style beveled border. JavaFX has no `box-shadow`, so we simulate it with **4-layer backgrounds and directional insets**.

### Outset bevel (buttons, raised panels)

White highlight on top + left; dark shadow on bottom + right.

```css
-fx-background-color: BORDER, HIGHLIGHT, SHADOW, FILL;
-fx-background-insets: 0, 1 2 2 1, 2 1 1 2, 2;
-fx-background-radius: 0;
```

How it works:
- **Layer 0** (`BORDER`): full rectangle at inset 0 — the 1px outer border.
- **Layer 1** (`HIGHLIGHT`): insets `top=1 right=2 bottom=2 left=1` — visible only on the **top and left** edges (1px each) because layers 2 and 3 cover the rest.
- **Layer 2** (`SHADOW`): insets `top=2 right=1 bottom=1 left=2` — visible only on the **bottom and right** edges (1px each) because layer 3 covers the interior.
- **Layer 3** (`FILL`): inset 2 all around — the actual background.

Standard button colours:
```css
-fx-background-color: #6b675e, #ffffff, #b8b4ab, linear-gradient(to bottom, #fdfdfb, #e6e3da);
```

### Inset bevel (text fields, sunken panels)

Reversed: dark shadow on top + left, light highlight on bottom + right.

```css
-fx-background-color: #6b675e, #a8a499, #ffffff, #ffffff;
-fx-background-insets: 0, 1 2 2 1, 2 1 1 2, 2;
```

Same inset positions — just swap the highlight and shadow colours.

### Pressed state

Swap positions 1 and 2 to invert the bevel — makes the button look pushed in.

### Focus ring (text fields)

Add a 5th layer at inset `-1` (extends 1px outside the node) for the accent glow:

```css
-fx-background-color: -alice-accent, -alice-accent-lo, #a8a499, #ffffff, #ffffff;
-fx-background-insets: -1, 0, 1 2 2 1, 2 1 1 2, 2;
```

---

## CSS Class Reference

All classes are in `src/alice/src/main/resources/css/styles.css`. One file, always — never add per-screen stylesheets.

### Layout

| Class | Element | Notes |
|---|---|---|
| `.appwin` | Root `VBox` of every screen | Sets `-alice-bg` background |
| `.content-area` | Inner `VBox` wrapping all content | Padding `20 28`, bg colour |
| `.titlebar` | `HBox` — custom window chrome | Dark gradient, 28px tall (for undecorated stage) |
| `.title-icon` | `Label` "A" in titlebar | 16×16 beveled orange square |
| `.title-text` | `Label` in titlebar | White bold 12.5px |
| `.win-btn` | Minimize / maximize buttons | 22×20 beveled chrome |
| `.win-btn-close` | Close button | Red variant |
| `.statusbar` | `HBox` at bottom of every screen | Chrome bg, 22px tall, 1px top border |
| `.status-cell` | `HBox` inside status bar | Padding, right border separator |
| `.status-cell-grow` | `Region` spacer in status bar | Fills remaining space |
| `.status-cell-last` | Last cell in status bar | No right border |
| `.status-dot` | `Region` — 8×8 circle | Green by default; add `.status-dot-warn` / `.status-dot-bad` |
| `.toolbar` | `HBox` toolbar area | Chrome bg, 36px, bottom border |
| `.sidebar` | `VBox` left nav | 200px wide, panel-2 bg, right border |

### Controls

| Class | Element | Notes |
|---|---|---|
| `.button` | All `Button` nodes (automatic) | Outset bevel, 26px min-height |
| `.btn-primary` | Primary action button | Orange gradient, white bold text |
| `.text-field` | All `TextField` (automatic) | Inset bevel, white fill |
| `.password-field` | All `PasswordField` (automatic) | Same as text-field |
| `.check-box` | All `CheckBox` (automatic) | Inset bevel on the box |
| `.hyperlink` | All `Hyperlink` (automatic) | accent-lo colour, underline on hover |

### Containers

| Class | Element | Notes |
|---|---|---|
| `.group` | `VBox` — fieldset-style box | White bg, 1px line border, 14px padding |
| `.group-title` | `Label` — legend text | bg-coloured background, bold 11.5px, positioned via negative margin to overlap the group's top border |
| `.panel` | Generic raised panel | Outset bevel |
| `.panel-sunken` | Recessed panel | Inset bevel, panel-2 fill |

### Text & badges

| Class | Element | Notes |
|---|---|---|
| `.field-label` | `Label` above a form field | 12px, ink-2 |
| `.brand-icon` | `Label` — 44×44 branding square | Orange beveled, mono font |
| `.brand-title` | `Label` — "A.L.I.C.E." | 18px bold |
| `.brand-subtitle` | `Label` — tagline | 11.5px muted |
| `.mono` | Any node showing hashes/keys | Cascadia Mono 11.5px, muted |
| `.panel-text` | Label inside a panel | 11.5px, ink-2 |
| `.error-label` | Error message | Red (`-alice-bad`) |
| `.success-label` | Success message | Green (`-alice-good`) |
| `.badge` | Inline status badge | 11px bold, 1px border; combine with `-ok`, `-warn`, `-bad`, `-info`, `-neutral`, `-accent` |

---

## Group Box Pattern

The mockup's group box (fieldset with a floating legend) is the most non-obvious pattern to reproduce in JavaFX. Here's the recipe:

**FXML:**
```xml
<VBox styleClass="group" spacing="10">
    <Label text="SECTION TITLE" styleClass="group-title">
        <VBox.margin><Insets top="-22" bottom="2"/></VBox.margin>
    </Label>
    <!-- content here -->
</VBox>
```

**How it works:**
1. `.group` has `padding: 14 14 12 14` and a 1px border.
2. The first child (`.group-title`) has `margin-top: -22`, pulling it upward so it overlaps the top border.
3. `.group-title` has `-fx-background-color: -alice-bg` which paints over the border line behind the text, creating the "cut-out legend" effect.
4. JavaFX does not clip VBox children by default, so the label renders outside the parent's bounds.

**When the group's parent has a different background** (e.g. white panel instead of bg), change the group-title background to match the parent — otherwise the legend strip will be visually mismatched.

---

## Screen Chrome Architecture

Every screen follows this vertical stack:

```
VBox (.appwin)
├── [HBox (.titlebar)]       ← only with undecorated stage
├── [HBox (.menubar)]         ← full-size screens only
├── [HBox (.toolbar)]         ← most full-size screens
├── HBox (content row)
│   ├── [VBox (.sidebar)]     ← full-size screens only
│   └── VBox (.content-area)  ← main content
└── HBox (.statusbar)
```

**Login** uses the compact variant: no titlebar (OS-decorated), no menu, no toolbar, no sidebar.  
**Dashboard** screens use the full variant with all chrome.

The OS window title is set in `App.java` via `primaryStage.setTitle(...)`. Controllers can update it when navigating: `App.getStage().setTitle("A.L.I.C.E. — Dashboard")`.

### Status bar cells

The status bar uses HBox children to create sectioned cells:

```xml
<HBox styleClass="statusbar" alignment="CENTER_LEFT">
    <HBox styleClass="status-cell" alignment="CENTER_LEFT">
        <Region styleClass="status-dot"/>
        <Label text="Connected: alice-api / Azure SQL"/>
    </HBox>
    <Region HBox.hgrow="ALWAYS" styleClass="status-cell-grow"/>
    <HBox styleClass="status-cell-last" alignment="CENTER_LEFT">
        <Label text="v0.4.1"/>
    </HBox>
</HBox>
```

Each `.status-cell` has a right border (separator). The grow region fills remaining space. The last cell has no right border.

---

## Sidebar Navigation

Full-size screens use a 200px sidebar with sectioned nav items. From the mockup:

**ADMIN** sidebar sections: Overview (Dashboard, Directory), Operations (Initiate Shipment, Accept Custody, Track Asset), Ledger (Audit Trail, Integrity Check), Administration (Manage Users, Address Book, Node Settings), Account (My Profile).

**SENDER** sidebar: Overview (Dashboard, Directory), Operations (Initiate Shipment, My Shipments, Track Asset), Ledger (Audit Trail), Identity (Address Book), Account (My Profile).

Each nav item has an icon (14×14 SVG in the mockup — use JavaFX SVGPath or Region with `-fx-shape`), a text label, and an active state (`.navitem.active`: accent-soft background, accent left border, bold text).

The sidebar header shows the signed-in user: initials avatar (28×28 accent square), display name, and role badge.

---

## Error Handling Pattern

Controllers show errors via a Label with `.error-label` style class. The label is hidden by default and shown on error:

```java
@FXML private Label errorLabel;

@FXML
private void initialize() {
    errorLabel.setManaged(false);  // takes no layout space
    errorLabel.setVisible(false);
}

private void showError(String message) {
    errorLabel.setText(message);
    errorLabel.setManaged(true);
    errorLabel.setVisible(true);
}

private void clearError() {
    errorLabel.setText("");
    errorLabel.setManaged(false);
    errorLabel.setVisible(false);
}
```

Using `setManaged(false)` (not just `setVisible(false)`) ensures the label collapses completely and doesn't leave a blank gap in the layout.

---

## Scene Navigation & Window Sizing

`App.loadScene(fxml)` validates the resource, loads the scene, applies shared CSS and
the central title/minimum-size mapping, then returns the controller for contextual
handoffs such as a selected asset ID:

```java
public static <T> T loadScene(String fxml) throws Exception {
    URL resource = App.class.getResource("/fxml/" + fxml);
    if (resource == null) throw new FileNotFoundException(fxml);
    FXMLLoader loader = new FXMLLoader(resource);
    Parent root = loader.load();
    Scene scene = new Scene(root);
    scene.getStylesheets().add(App.class.getResource("/css/styles.css").toExternalForm());
    primaryStage.setScene(scene);
    primaryStage.setTitle(titleFor(fxml));
    primaryStage.setMinWidth("login.fxml".equals(fxml) ? 460 : 900);
    primaryStage.setMinHeight("login.fxml".equals(fxml) ? 560 : 600);
    primaryStage.sizeToScene();
    primaryStage.centerOnScreen();
    return loader.getController();
}
```

Each FXML root defines its own `prefWidth` and `prefHeight`. When navigating between screens of different sizes (login 460×534 → dashboard 1100×720), the stage resizes and re-centres automatically.

---

## Reference Implementation: Login Screen

The login screen (`login.fxml` + `LoginController.java`) is the canonical example. Study it before building any other screen.

### File structure
```
src/alice/src/main/resources/fxml/login.fxml
src/alice/src/main/resources/css/styles.css
src/alice/src/main/java/com/alice/ui/LoginController.java
src/alice/src/main/java/com/alice/ui/App.java
```

### Layout (top to bottom)
1. **Branding header** — HBox: 44×44 `.brand-icon` + VBox (`.brand-title` + `.brand-subtitle`)
2. **Sign In group** — VBox `.group` with `.group-title` legend, two field stacks (label + input), checkbox
3. **Error label** — hidden by default, appears between group and buttons
4. **Button row** — HBox right-aligned: Cancel (`.button`) + Sign In (`.btn-primary`)
5. **Spacer** — `Region VBox.vgrow="ALWAYS"` pushes bottom panel down
6. **Bottom panel** — HBox `.panel-sunken`: "New here?" label + register hyperlink + spacer + "SHA-256 · secp256r1" mono label
7. **Status bar** — HBox `.statusbar`: green dot + connection text | spacer | version

### Controller highlights
- `initialize()` hides the error label, restores the remembered username, and focuses the appropriate field
- `onLogin()` validates, runs `AuthService.login()` in a JavaFX `Task`, then routes by role via `App.loadScene()`
- `onRegister()` navigates to `register.fxml`
- `onCancel()` calls `Platform.exit()`
- Enter key in either text field triggers `onLogin` (via `onAction="#onLogin"` in FXML)

## Reference Implementation: Admin Dashboard

The admin dashboard (`admin_dashboard.fxml` + `AdminDashboardController.java`) is the first full-size functional screen. It follows the mockup's titlebar, menu bar, toolbar, sidebar, metric cards, recent ledger table, chain-tip strip, system-health panel, and status bar.

Functional wiring:
- `AdminDashboardService.getDashboard()` calls `GET /api/admin/dashboard` for live summary, recent ledger activity, and chain-tip data.
- `IntegrityService.runIntegrityCheck()` powers the toolbar/sidebar integrity action and refreshes the dashboard afterward.
- `UserManagementService` powers the Manage Users dialog: list users, update role, and suspend/reactivate accounts.
- `ShipmentService` powers the New Shipment dialog.
- `CustodyService` powers the Accept Custody dialog.
- `AssetQueryService` powers Track Asset, Audit Trail, and asset-ID searches.

### Asynchronous work and signing-key lifecycle

All network-backed actions on active screens run in daemon JavaFX `Task`s. Buttons,
progress indicators and status labels expose the running state; success/failure
handlers update controls on the JavaFX thread. Controllers do not perform HTTP or
JDBC calls directly on the UI thread.

Login and registration also receive an opaque 12-hour API access token. The desktop
keeps it only in the process-memory `BearerTokenStore`; every `ApiClient` instance
adds `Authorization: Bearer ...` to protected requests. A local expiry or protected
API `401` clears the token and sends the user back to login. Logout makes a
best-effort revocation request, then immediately clears the token, UI user, and
signing-key state. The “Remember username” checkbox persists only the username.

Private keys remain client-side:

- Registration receives the private key once, caches it for the registration flow,
  attempts to store an AES-256-GCM encrypted copy at
  `~/.alice/keys/<sha256-public-key>.dat`, and requires a separate plaintext `.key`
  backup before completion. Account-specific files let multiple local users coexist.
  A local-store failure does not discard the one-time key; the UI warns the user to
  save the manual backup.
- Login uses the entered password to auto-decrypt only that account's local key,
  then verifies that it derives the signed-in public key before caching it. A matching
  legacy `~/.alice/keystore.dat` is migrated safely without deleting the source.
- Profile can load a `.key` or `.txt` file, extracts the key, verifies the same
  public/private-key match, and caches it for the current session only.
- Transaction screens reuse the cached session key or prompt for one; the dedicated
  forms verify key ownership before submission. The key signs locally and is never
  sent to `alice-api`; logout clears both user and key session state.

---

## Adding or Changing a Screen

Follow this checklist for every new screen. The login screen sets the pattern; the [handover checklist](../handover/gui-handover-checklist.md) formalises the contract.

### 1. Read the mockup

Find the screen in the handoff bundle's `screens.jsx` or `screens-extra.jsx`. Note:
- Window size (compact 460×560 or full 1100×720)
- Chrome: which of titlebar / menubar / toolbar / sidebar are shown
- Status bar cells and their content
- Layout structure: grid columns, panels, groups, tables

### 2. Create the FXML

File: `src/alice/src/main/resources/fxml/<name>.fxml`

Start with this skeleton for a full-size screen:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<?import javafx.scene.control.*?>
<?import javafx.scene.layout.*?>
<?import javafx.geometry.*?>

<VBox xmlns:fx="http://javafx.com/fxml"
      fx:controller="com.alice.ui.<Name>Controller"
      styleClass="appwin"
      prefWidth="1100" prefHeight="720">

    <!-- Toolbar (if needed) -->
    <HBox styleClass="toolbar">
        <!-- toolbar buttons -->
    </HBox>

    <!-- Main content row -->
    <HBox VBox.vgrow="ALWAYS">
        <!-- Sidebar -->
        <VBox styleClass="sidebar">
            <!-- nav items -->
        </VBox>

        <!-- Content area -->
        <VBox styleClass="content-area" HBox.hgrow="ALWAYS">
            <!-- screen content -->
        </VBox>
    </HBox>

    <!-- Status bar -->
    <HBox styleClass="statusbar" alignment="CENTER_LEFT">
        <HBox styleClass="status-cell" alignment="CENTER_LEFT">
            <Region styleClass="status-dot"/>
            <Label text="Connected"/>
        </HBox>
        <Region HBox.hgrow="ALWAYS" styleClass="status-cell-grow"/>
        <HBox styleClass="status-cell-last" alignment="CENTER_LEFT">
            <Label text="User · ROLE"/>
        </HBox>
    </HBox>
</VBox>
```

### 3. Create the controller

File: `src/alice/src/main/java/com/alice/ui/<Name>Controller.java`

Rules (from [conventions.md](../conventions.md)):
- All service calls go through service classes — **never call DAOs from controllers**
- Never import `javafx.*` in service/db/model/blockchain packages
- Errors shown via `showError()` / `clearError()` pattern (see above)
- Each controller gets its own class — don't extend a shared base unless there's a real reason

### 4. Add CSS classes (if needed)

Extend `styles.css` — don't create a new file. Most screens need no new CSS because the existing classes cover buttons, inputs, groups, panels, tables, and badges.

If you do add classes, follow the naming convention:
- Layout: `.screen-name-detail` (e.g. `.integrity-chainstrip`)
- State: existing token colours, never raw hex

### 5. Wire navigation

Add `App.loadScene("<name>.fxml")` where appropriate. Update sidebar nav items in other screens to navigate here.

### 6. Test

```bash
cd src/alice
.\mvnw javafx:run
```

Verify:
- Screen renders with correct layout and styling
- Service calls work against the API (login first, then navigate)
- Error states display correctly
- Navigation to/from this screen works

---

## Mockup to JavaFX Translation Cheat Sheet

| HTML/CSS (mockup) | JavaFX equivalent |
|---|---|
| `<div>` with flex column | `VBox` |
| `<div>` with flex row | `HBox` |
| `flex: 1` / `flex-grow` | `VBox.vgrow="ALWAYS"` or `HBox.hgrow="ALWAYS"` on a `Region` |
| `gap: 10px` | `spacing="10"` on VBox/HBox |
| `padding: 14px` | `<padding><Insets topRightBottomLeft="14"/></padding>` |
| `margin-top: 8px` | `<VBox.margin><Insets top="8"/></VBox.margin>` |
| `border: 1px solid #color` | `-fx-border-color: #color; -fx-border-width: 1;` |
| `box-shadow: inset ...` | 4-layer background trick (see Bevel Technique) |
| `linear-gradient(180deg, A, B)` | `linear-gradient(to bottom, A, B)` |
| `font-family: var(--font-mono)` | `-fx-font-family: "Cascadia Mono", "Consolas", monospace;` |
| `text-transform: uppercase` | Write the text in uppercase in the FXML (no JavaFX equivalent) |
| `letter-spacing` | Not supported in JavaFX CSS — skip |
| `overflow: auto` | Wrap in `ScrollPane` |
| `position: absolute` | Use `translateY`, negative margins, or `AnchorPane` |
| `display: grid; grid-template-columns` | `GridPane` with `ColumnConstraints` |
| `border-radius` | `-fx-background-radius` (not `-fx-border-radius` for layered backgrounds) |
| SVG icons (14×14) | `Region` with `-fx-shape` (SVG path) and `-fx-background-color`, or `SVGPath` node |

---

## What NOT to Do

- **Don't fork `styles.css`** into per-screen files. One file, always.
- **Don't use JavaFX's default Modena theme colours.** The global `.root` overrides `focus-color` and `faint-focus-color` to transparent. If a control looks "Modena blue", you missed a style override.
- **Don't hardcode hex colours** in FXML `style="..."` attributes. Use CSS classes that reference the looked-up colour tokens.
- **Don't call DAOs from controllers.** Service layer only.
- **Don't use `border-radius`** — the design is deliberately square.
- **Don't import `javafx.*`** in any package except `com.alice.ui`.
