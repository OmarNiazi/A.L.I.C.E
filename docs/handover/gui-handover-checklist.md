# GUI Handover Checklist

Historical checklist for Umer's GUI handover. The GUI implementation and bearer-auth
migration now supersede several unchecked planning items below; use the current area
docs as the implementation source of truth. Owner: Omar.

The plan: Umer takes over the JavaFX UI layer (`com.alice.ui` excluding `ConsoleApp`). Backend services + DAOs stay with Omar. The console runner remains as a reference/debug tool.

---

## Pre-handover (Omar)

- [ ] All services that the GUI will call have a stable public API
  - [x] `AuthService.login()`, `register()`, `logout()`, `getCurrentUser()`, `getCurrentPrivateKey()`
  - [x] Desktop bearer-token storage, protected-request headers, `401` expiry handling, and logout revocation
  - [ ] `ShipmentService.initiateShipment(...)` (UC-03)
  - [ ] `CustodyService.acceptCustody(...)` (UC-04)
  - [ ] `DeliveryService.confirmDelivery(...)` (UC-05)
  - [ ] `DamageService.reportDamage(...)` (UC-06)
  - [ ] `AssetTrackingService.getAssetStatus(...)` (UC-09)
  - [ ] `AuditService.getAuditTrail(...)` (UC-10)
  - [ ] `IntegrityService.runIntegrityCheck(...)` (UC-11)
  - [ ] `AdminService.*` (UC-12)
- [ ] Each service has at least happy-path + one failure-path integration test
- [ ] Naming + signatures stable — no rename churn after handover begins
- [ ] [docs/areas/auth.md](../areas/auth.md) and equivalent area docs accurate for every service
- [ ] [docs/data-model.md](../data-model.md) reflects current schema
- [ ] [docs/conventions.md](../conventions.md) up to date

## Handover meeting (both)

- [ ] Walk through the console flow end-to-end (Omar driving)
- [ ] Walk through the existing JavaFX login + register screens (where Umer picks up)
- [ ] Review [docs/setup-guide.md](../setup-guide.md) — Umer runs it on a fresh clone in front of Omar
- [ ] Show a worked example of calling a service from a JavaFX controller — `LoginController.onLogin()` is the canonical reference
- [ ] Cover the FXML/CSS conventions in [docs/areas/java-setup.md](../areas/java-setup.md)
- [ ] Decide: does each role's dashboard get its own controller, or share `DashboardController` with role checks?

## Onboarding (Umer)

- [ ] Clone the repo
- [ ] Complete [docs/setup-guide.md](../setup-guide.md) end to end — DB connection works, tests pass
- [ ] Register a disposable non-admin account, then authenticate with that account
- [ ] Run the JavaFX app via `.\mvnw javafx:run` — login screen renders
- [ ] Read [docs/project-design.md](../project-design.md) sequence diagrams for UCs you'll wire up
- [ ] Read [docs/areas/auth.md](../areas/auth.md) (auth flow you'll preserve)
- [ ] Read [docs/conventions.md](../conventions.md) (naming, error handling, where things go)

## Scope of Umer's ownership

- ✅ Owns: every file under `src/alice/src/main/resources/fxml/`
- ✅ Owns: `com.alice.ui.*Controller` (every controller class)
- ✅ Owns: `src/alice/src/main/resources/css/styles.css`
- ✅ Can refactor: scene navigation in `App.java` (but flag breaking changes)
- ⚠️ Touch with care: `ConsoleApp.java` — it's a temporary parallel UI, may be retired
- ❌ Out of scope: `com.alice.service.*`, `com.alice.db.*`, `com.alice.blockchain.*`, `com.alice.model.*`

If a service signature needs to change to support the GUI, file a request in WhatsApp and Omar will adjust + update tests. Don't edit services directly.

## Per-screen build template

For each new screen Umer builds:

- [ ] FXML file in `src/alice/src/main/resources/fxml/`
- [ ] Controller class in `com.alice.ui` — `<Screen>Controller`
- [ ] CSS additions in `styles.css` (extend existing classes; don't add file-specific stylesheets)
- [ ] Wired into navigation via `App.loadScene("...fxml")`
- [ ] All service calls go through their service class (no DAO calls from controllers)
- [ ] Protected calls use `ApiClient` bearer helpers; never add `callerPK` or `X-Caller-PK`
- [ ] A `SessionExpiredException`/protected `401` returns the user to login
- [ ] Errors shown via `errorLabel` / `successLabel` pattern
- [ ] Manual test: golden path + at least one error case

## Definition of done (per UC GUI)

- [ ] Screen renders correctly on `mvn javafx:run`
- [ ] Backend service call works against Azure DB
- [ ] Equivalent console-flow option in `ConsoleApp` is marked `[GUI: see <Screen>Controller]` (or removed if console no longer needed)
- [ ] Manual test pass with a freshly registered real-key user in the appropriate role
- [ ] Brief screenshot or screen recording in WhatsApp

## Post-handover

- [ ] [memory/team.md](../../memory/team.md) updated to remove "(handover pending)"
- [ ] [memory/project-state.md](../../memory/project-state.md) updated
- [ ] [docs/areas/console-app.md](../areas/console-app.md) reviewed — retire console runner if appropriate

---

This checklist is a *dummy* — Omar will refine it the day before actual handover. Don't treat the unchecked items above as authoritative gaps yet.
