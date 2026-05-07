# Sender Workspace — Implementation Plan

Implementation roadmap for the "Sender Workspace" dashboard as defined in the provided mockup.

## 1. Requirement Analysis
The Sender Workspace is a user-centric dashboard focused on tracking shipments initiated by the current user.

### Key Visual Components:
- **Greeting & Highlight:** "Good afternoon, Ahmad. You have 3 shipments in transit..."
- **Personal Metrics:** 4 summary tiles (Total lifetime, In Transit, Delivered all-time, Damage Reports).
- **My Active Shipments:** Table showing Asset ID, Receiver, Current Holder, Status, Created date, and Block height.
- **Quick Actions:** A 2x2 grid of shortcut buttons for UC-03, UC-09, UC-10, and UC-01.
- **My Wallet:** Panel displaying the user's Public Key, Algorithm (secp256r1), signed transaction count, and backup status.

## 2. Logic Layer Gap Analysis (Backend)

| Dashboard Feature | Logic Status | Action Required |
| :--- | :--- | :--- |
| **User Metrics** | **Missing** | New Proc: `sp_GetSenderSummary(@public_key)` to count assets by status where user is the sender. |
| **Active Shipments** | **Partial** | The view `vw_AssetCurrentStatus` has the data, but we need a filtered proc: `sp_GetSenderActiveShipments(@public_key)`. |
| **Wallet Stats** | **Partial** | User PK is in the session; "Signed Txs" count needs a query: `SELECT COUNT(*) FROM LedgerTransaction WHERE sender_public_key = @pk`. |
| **Greeting Logic** | **Missing** | Needs a "Time of Day" greeting utility in the Java Controller. |

## 3. Implementation Steps

### Phase 1: Database (SQL)
- Implement `sp_GetSenderDashboard` which returns three result sets:
    1. Summary counts (Total, Transit, Delivered, Damaged).
    2. Top 10 most recent active shipments from `vw_AssetCurrentStatus`.
    3. Wallet info (Transaction count).

### Phase 2: API Layer (`alice-api`)
- **DTO:** Create `SenderDashboardResponse`.
- **DAO:** Add `getSenderDashboard(publicKey)` to `DashboardDAO`.
- **Controller:** Add `GET /api/sender/dashboard` endpoint.

### Phase 3: Desktop GUI (`src/alice`)
- **FXML:** Update `sender_dashboard.fxml` to mirror the sidebar, metrics, and table layout shown in the mockup.
- **Controller:** Extend `DashboardController` or create `SenderDashboardController` to:
    - Call the new API endpoint on initialize.
    - Implement a `CellFactory` for the shipment status badges.
    - Map "Quick Action" buttons to the existing scene-loading logic.

## 4. Documentation Update
- Register the new endpoint in `docs/areas/api.md`.
- Update `docs/project-design.md` implementation status.

## 5. Risk Assessment
- **Role Isolation:** Ensure the `X-Caller-PK` header is strictly used so users cannot view other senders' dashboards.
- **Null Safety:** Handle cases where a new sender has 0 shipments gracefully.
