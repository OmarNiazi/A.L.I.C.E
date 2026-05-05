# Java / Maven / JavaFX Setup

For a teammate setting up from scratch, see [docs/setup-guide.md](../setup-guide.md). This file is a reference for the layout and conventions, not a tutorial.

## Project Location
```
src/alice/                  ← Maven project root
├── pom.xml
├── mvnw / mvnw.cmd         ← Maven wrapper — always used; never bare `mvn`
├── .mvn/                   ← wrapper distribution config
└── src/
    ├── main/
    │   ├── java/com/alice/
    │   │   ├── db/           ← DBConnection (singleton, reads config.properties), DAOs
    │   │   ├── blockchain/   ← CryptoUtil, Wallet, Block, Blockchain, Transaction (+4 subtypes)
    │   │   ├── model/        ← Plain Java objects (User, ShipmentAsset)
    │   │   ├── service/      ← Business logic (AuthService, ShipmentService, etc.)
    │   │   └── ui/           ← JavaFX controllers, App.java, ConsoleApp.java
    │   └── resources/
    │       ├── config.properties     ← gitignored — copy from /config.properties.example
    │       ├── fxml/                 ← One .fxml file per screen
    │       └── css/styles.css        ← Single shared dark theme
    └── test/java/                    ← Mirror of main package structure
```

## Dependencies (pom.xml)
| Dependency | Version | Purpose |
|---|---|---|
| `org.openjfx:javafx-controls` | 21.0.2 | UI controls |
| `org.openjfx:javafx-fxml` | 21.0.2 | FXML screen loading |
| `com.microsoft.sqlserver:mssql-jdbc` | 12.6.0.jre11 | SQL Server / Azure SQL connection |
| `org.junit.jupiter:junit-jupiter` | 5.10.2 | Unit + integration testing |
| `org.openjfx:javafx-maven-plugin` | 0.0.8 | Run/package the JavaFX app |
| `maven-surefire-plugin` | 3.2.5 | Test runner — `argLine: -Dfile.encoding=UTF-8` overrides Windows IBM437 default |

## How to Run

**Always via Maven wrapper, never IntelliJ's green play button on the JavaFX entry point.**

JavaFX requires module-path arguments that only the Maven plugin provides. Direct run on `App.java` gives:
> `Error: JavaFX runtime components are missing`

```bash
cd src/alice
.\mvnw javafx:run                                            # JavaFX UI
.\mvnw exec:java "-Dexec.mainClass=com.alice.ui.ConsoleApp"   # Console runner
.\mvnw test                                                  # Unit tests only
.\mvnw test "-Dgroups=integration"                            # Include DB tests
```

**Why `.\mvnw` and not `mvn`:** Maven is not installed globally on team machines. The wrapper bundles its own. See [troubleshooting.md](../troubleshooting.md#mvn-is-not-recognized-as-the-name-of-a-cmdlet).

The console runner has no JavaFX dependency and CAN be run directly via IntelliJ → right-click `ConsoleApp.java` → Run.

## Entry Points
| Class | Purpose |
|---|---|
| `com.alice.ui.App` | JavaFX `Application` subclass — UI entry point, scene navigation |
| `com.alice.ui.ConsoleApp` | Text-based runner — backend verification while GUI is in flight |
| `com.alice.db.DBTest` | Sanity-check DB connection — prints success or stack trace |

## Scene Navigation Pattern (JavaFX)
```java
App.loadScene("login.fxml");           // → login screen
App.loadScene("admin_dashboard.fxml"); // → admin dashboard
```
FXML files live in `src/main/resources/fxml/`. CSS is auto-applied in `App.loadScene()`.

## CSS Conventions
Single file: `styles.css`. Don't add per-screen stylesheets — extend existing classes.

| Class | Used on |
|---|---|
| `.root` | Root VBox of every screen |
| `.header` | Top banner with app title |
| `.app-title` | "A.L.I.C.E" heading |
| `.app-subtitle` | Tagline below the title |
| `.form-box` | Form container VBox |
| `.form-title` | Form section heading |
| `.field-label` | Label above an input |
| `.input-field` | TextFields, PasswordFields, ComboBoxes |
| `.primary-btn` | Main action button (blue fill) |
| `.secondary-btn` | Secondary action (transparent, blue border) |
| `.error-label` | Red error messages |
| `.success-label` | Green success messages |

Theme is dark mode — see the colour palette at the top of `styles.css`.

## Screens Built
| FXML | Controller | Status |
|---|---|---|
| `login.fxml` | `LoginController` | Complete |
| `register.fxml` | `RegisterController` | Complete |
| `admin_dashboard.fxml` | `DashboardController` | Placeholder |
| `sender_dashboard.fxml` | `DashboardController` | Placeholder |
| `courier_dashboard.fxml` | `DashboardController` | Placeholder |
| `receiver_dashboard.fxml` | `DashboardController` | Placeholder |

The 4 dashboard FXMLs share `DashboardController` for now (welcome label + logout button only). Each will get its own controller as features land — see [docs/handover/gui-handover-checklist.md](../handover/gui-handover-checklist.md).

## Adding a new screen

1. Create the FXML in `src/alice/src/main/resources/fxml/<name>.fxml`.
2. Create the controller in `com.alice.ui.<Name>Controller`.
3. Wire the FXML's `fx:controller` attribute to the controller class.
4. Add a navigation call somewhere — `App.loadScene("<name>.fxml")`.
5. CSS — extend existing classes in `styles.css`; don't introduce a new file.

See [docs/conventions.md](../conventions.md) for naming and the principle that controllers must call services, never DAOs directly.

## Test convention recap

See [src/alice/src/test/java/CLAUDE.md](../../src/alice/src/test/java/CLAUDE.md) for the canonical conventions. Quick reference:

- Unit tests: any test that doesn't touch the DB. Run by default.
- Integration tests: tagged `@Tag("integration")`, extend `DatabaseIntegrationTest`. Run with `-Dgroups=integration`.
- One test class per production class. Method names: `methodName_scenario_expectedOutcome`.
- Prime directive: when a test fails, fix the code — never weaken the assertion.
