# Java / Maven / JavaFX Setup

## Project Location
```
src/alice/          ← Maven project root
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/alice/
    │   │   ├── db/           ← DBConnection, DAOs
    │   │   ├── blockchain/   ← CryptoUtil, Block, Blockchain (future)
    │   │   ├── model/        ← Plain Java objects (User, ShipmentAsset, etc.)
    │   │   ├── service/      ← Business logic (AuthService, ShipmentService, etc.)
    │   │   └── ui/           ← JavaFX controllers + App.java
    │   └── resources/
    │       ├── fxml/         ← One .fxml file per screen
    │       └── css/
    │           └── styles.css
    └── test/java/
```

## Dependencies (pom.xml)
| Dependency | Version | Purpose |
|---|---|---|
| `org.openjfx:javafx-controls` | 21.0.2 | UI controls |
| `org.openjfx:javafx-fxml` | 21.0.2 | FXML screen loading |
| `com.microsoft.sqlserver:mssql-jdbc` | 12.6.0.jre11 | SQL Server connection |
| `org.junit.jupiter:junit-jupiter` | 5.10.2 | Unit testing |
| `org.openjfx:javafx-maven-plugin` | 0.0.8 | Run/package the app |

## How to Run
**Always use Maven, never IntelliJ's green play button.**

JavaFX requires module path arguments that only the Maven plugin provides. Direct run via IntelliJ gives:
> `Error: JavaFX runtime components are missing`

**Options:**
- Maven panel (right side) → Plugins → javafx → `javafx:run`
- IntelliJ Run Configuration → Maven goal: `javafx:run` (working dir: `src/alice`)
- Terminal: `cd src/alice && mvn javafx:run`

## Entry Point
`com.alice.ui.App` — extends `javafx.application.Application`.

`App.loadScene("screen.fxml")` is the global navigation utility. All controllers call this to switch screens.

## Scene Navigation Pattern
```java
App.loadScene("login.fxml");           // → login screen
App.loadScene("admin_dashboard.fxml"); // → admin dashboard
```
FXML files live in `src/main/resources/fxml/`. CSS is auto-applied in `App.loadScene()`.

## CSS Conventions
Single file: `styles.css`. Key style classes:
| Class | Used on |
|---|---|
| `.root` | Root VBox of every screen |
| `.header` | Top banner with app title |
| `.app-title` | "A.L.I.C.E" heading |
| `.form-box` | Form container VBox |
| `.input-field` | TextFields, PasswordFields, ComboBoxes |
| `.primary-btn` | Main action button (blue fill) |
| `.secondary-btn` | Secondary action (transparent, blue border) |
| `.error-label` | Red error messages |
| `.success-label` | Green success messages |

## Screens Built
| FXML | Controller | Status |
|---|---|---|
| `login.fxml` | `LoginController` | Complete |
| `register.fxml` | `RegisterController` | Complete |
| `admin_dashboard.fxml` | `DashboardController` | Placeholder |
| `sender_dashboard.fxml` | `DashboardController` | Placeholder |
| `courier_dashboard.fxml` | `DashboardController` | Placeholder |
| `receiver_dashboard.fxml` | `DashboardController` | Placeholder |
