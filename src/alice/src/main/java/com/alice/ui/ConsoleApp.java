package com.alice.ui;

import com.alice.model.User;
import com.alice.service.AssetQueryService;
import com.alice.service.AuthService;
import com.alice.service.CustodyService;
import com.alice.service.DamageService;
import com.alice.service.DeliveryService;
import com.alice.service.IntegrityService;
import com.alice.service.ShipmentService;
import com.alice.service.UserManagementService;
import com.alice.api.ApiClient;

import java.util.Date;
import java.util.List;
import java.util.Scanner;

public class ConsoleApp {

    private static final Scanner sc = new Scanner(System.in);
    private static final ApiClient apiClient = new ApiClient();
    private static final AuthService authService = new AuthService();
    private static final ShipmentService shipmentService = new ShipmentService(apiClient);
    private static final CustodyService custodyService = new CustodyService(apiClient);
    private static final DeliveryService deliveryService = new DeliveryService(apiClient);
    private static final DamageService damageService = new DamageService(apiClient);
    private static final AssetQueryService assetQueryService = new AssetQueryService(apiClient);
    private static final IntegrityService integrityService = new IntegrityService(apiClient);
    private static final UserManagementService userManagementService = new UserManagementService(apiClient);

    public static void main(String[] args) {
        System.out.println("=============================");
        System.out.println("        A . L . I . C . E   ");
        System.out.println("=============================");

        while (true) {
            mainMenu();
        }
    }

    // -- Main menu -------------------------------------------------------------

    private static void mainMenu() {
        System.out.println("\n1. Login");
        System.out.println("2. Register");
        System.out.println("0. Exit");
        System.out.print("> ");

        switch (sc.nextLine().trim()) {
            case "1" -> doLogin();
            case "2" -> doRegister();
            case "0" -> { System.out.println("Goodbye."); System.exit(0); }
            default  -> System.out.println("Invalid option.");
        }
    }

    // -- Login -----------------------------------------------------------------

    private static void doLogin() {
        System.out.println("\n--- Login ---");
        System.out.print("Username: ");
        String username = sc.nextLine().trim();
        System.out.print("Password: ");
        String password = sc.nextLine();

        try {
            User user = authService.login(username, password);
            if (user == null) {
                System.out.println("Invalid username or password.");
                return;
            }
            System.out.println("\nWelcome, " + user.getFriendlyName() + " [" + user.getRole() + "]");
            roleMenu(user);
        } catch (Exception e) {
            System.out.println("Connection error: " + e.getMessage());
        }
    }

    // -- Register --------------------------------------------------------------

    private static void doRegister() {
        System.out.println("\n--- Register ---");

        System.out.print("Username: ");
        String username = sc.nextLine().trim();

        System.out.print("Password: ");
        String password = sc.nextLine();
        System.out.print("Confirm password: ");
        String confirm = sc.nextLine();

        if (!password.equals(confirm)) {
            System.out.println("Passwords do not match.");
            return;
        }
        if (password.length() < 6) {
            System.out.println("Password must be at least 6 characters.");
            return;
        }

        System.out.print("Full name: ");
        String name = sc.nextLine().trim();

        System.out.println("Role:");
        System.out.println("  1. SENDER");
        System.out.println("  2. COURIER");
        System.out.println("  3. RECEIVER");
        System.out.print("> ");
        String role = switch (sc.nextLine().trim()) {
            case "1" -> "SENDER";
            case "2" -> "COURIER";
            case "3" -> "RECEIVER";
            default  -> null;
        };
        if (role == null) {
            System.out.println("Invalid role selection.");
            return;
        }

        try {
            System.out.println("\nRegistering...");
            User user = authService.register(username, password, name, role);

            System.out.println("\n==============================");
            System.out.println("       YOUR PRIVATE KEY       ");
            System.out.println("==============================");
            System.out.println(AuthService.getCurrentPrivateKey());
            System.out.println("==============================");
            System.out.println("WARNING: Copy this now. It will not be shown again.");
            System.out.print("\nPress ENTER to continue...");
            sc.nextLine();

            System.out.println("\nAuto-login as " + user.getFriendlyName() + " [" + user.getRole() + "]");
            roleMenu(user);

        } catch (IllegalArgumentException e) {
            System.out.println("Registration failed: " + e.getMessage());
        } catch (Exception e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    // -- Role dispatch ---------------------------------------------------------

    private static void roleMenu(User user) {
        switch (user.getRole()) {
            case ADMIN    -> adminMenu(user);
            case SENDER   -> senderMenu(user);
            case COURIER  -> courierMenu(user);
            case RECEIVER -> receiverMenu(user);
        }
    }

    // -- Admin menu ------------------------------------------------------------

    private static void adminMenu(User user) {
        while (true) {
            if (returnToLoginIfSessionExpired()) return;
            System.out.println("\n=== ADMIN MENU - " + user.getFriendlyName() + " ===");
            System.out.println("1. Run Integrity Check");
            System.out.println("2. Get Asset Status");
            System.out.println("3. View Audit Trail");
            System.out.println("4. Manage Identities      [not yet implemented]");
            System.out.println("5. Manage Node Config     [not yet implemented]");
            System.out.println("6. Manage Users");
            System.out.println("0. Logout");
            System.out.print("> ");

            String choice = sc.nextLine().trim();
            if (choice.equals("0")) { doLogout(); return; }
            if (choice.equals("1")) { doRunIntegrityCheck(user); continue; }
            if (choice.equals("2")) { doGetAssetStatus(user); continue; }
            if (choice.equals("3")) { doViewAuditTrail(user); continue; }
            if (choice.equals("6")) { doManageUsers(user); continue; }
            System.out.println("[Coming soon]");
        }
    }

    // -- Sender menu -----------------------------------------------------------

    private static void senderMenu(User user) {
        while (true) {
            if (returnToLoginIfSessionExpired()) return;
            System.out.println("\n=== SENDER MENU - " + user.getFriendlyName() + " ===");
            System.out.println("1. Initiate Shipment");
            System.out.println("2. Get Asset Status");
            System.out.println("3. View Audit Trail");
            System.out.println("0. Logout");
            System.out.print("> ");

            String choice = sc.nextLine().trim();
            if (choice.equals("0")) { doLogout(); return; }
            if (choice.equals("1")) { doInitiateShipment(user); continue; }
            if (choice.equals("2")) { doGetAssetStatus(user); continue; }
            if (choice.equals("3")) { doViewAuditTrail(user); continue; }
            System.out.println("[Coming soon]");
        }
    }

    // -- Courier menu ----------------------------------------------------------

    private static void courierMenu(User user) {
        while (true) {
            if (returnToLoginIfSessionExpired()) return;
            System.out.println("\n=== COURIER MENU - " + user.getFriendlyName() + " ===");
            System.out.println("1. Accept Custody");
            System.out.println("2. Report Damage");
            System.out.println("3. Get Asset Status");
            System.out.println("4. View Audit Trail");
            System.out.println("0. Logout");
            System.out.print("> ");

            String choice = sc.nextLine().trim();
            if (choice.equals("0")) { doLogout(); return; }
            if (choice.equals("1")) { doAcceptCustody(user); continue; }
            if (choice.equals("2")) { doReportDamage(user); continue; }
            if (choice.equals("3")) { doGetAssetStatus(user); continue; }
            if (choice.equals("4")) { doViewAuditTrail(user); continue; }
            System.out.println("[Coming soon]");
        }
    }

    // -- Receiver menu ---------------------------------------------------------

    private static void receiverMenu(User user) {
        while (true) {
            if (returnToLoginIfSessionExpired()) return;
            System.out.println("\n=== RECEIVER MENU - " + user.getFriendlyName() + " ===");
            System.out.println("1. Confirm Delivery");
            System.out.println("2. Report Damage");
            System.out.println("3. Get Asset Status");
            System.out.println("4. View Audit Trail");
            System.out.println("0. Logout");
            System.out.print("> ");

            String choice = sc.nextLine().trim();
            if (choice.equals("0")) { doLogout(); return; }
            if (choice.equals("1")) { doConfirmDelivery(user); continue; }
            if (choice.equals("2")) { doReportDamage(user); continue; }
            if (choice.equals("3")) { doGetAssetStatus(user); continue; }
            if (choice.equals("4")) { doViewAuditTrail(user); continue; }
            System.out.println("[Coming soon]");
        }
    }

    // -- Logout ----------------------------------------------------------------

    private static void doLogout() {
        AuthService.logout();
        System.out.println("Logged out.");
    }

    private static boolean returnToLoginIfSessionExpired() {
        if (AuthService.getCurrentUser() != null) return false;
        System.out.println("\nYour API session expired. Please log in again.");
        return true;
    }

    // -- UC-03: Initiate Shipment ----------------------------------------------

    private static void doInitiateShipment(User user) {
        System.out.println("\n--- Initiate Shipment (UC-03) ---");
        
        System.out.print("Enter Receiver's Public Key: ");
        String receiverPK = sc.nextLine().trim();
        
        System.out.print("Enter Shipment Metadata (e.g. {\"item\":\"Laptop\"}): ");
        String metadata = sc.nextLine().trim();
        
        String privateKeyConfig = AuthService.getCurrentPrivateKey();
        if (privateKeyConfig == null) {
            System.out.print("Enter your Private Key (Hex) to sign the transaction: ");
            privateKeyConfig = sc.nextLine().trim();
        } else {
            System.out.println("Using Private Key from session...");
        }

        try {
            System.out.println("Processing...");
            String assetId = shipmentService.initiateShipment(user, receiverPK, metadata, privateKeyConfig);
            System.out.println("\nSUCCESS: Shipment Initiated!");
            System.out.println("Asset ID: " + assetId);
        } catch (Exception e) {
            System.out.println("\nERROR: Failed to initiate shipment.");
            System.out.println("Reason: " + e.getMessage());
        }
    }

    // -- UC-05: Confirm Delivery -----------------------------------------------

    private static void doConfirmDelivery(User user) {
        System.out.println("\n--- Confirm Delivery (UC-05) ---");

        System.out.print("Asset ID: ");
        String assetId = sc.nextLine().trim();

        System.out.println("Delivery condition:");
        System.out.println("  1. DELIVERED");
        System.out.println("  2. DELIVERED_DAMAGED");
        System.out.print("> ");
        String deliveryStatus = switch (sc.nextLine().trim()) {
            case "1" -> "DELIVERED";
            case "2" -> "DELIVERED_DAMAGED";
            default  -> null;
        };
        if (deliveryStatus == null) {
            System.out.println("Invalid selection.");
            return;
        }

        String privateKeyHex = AuthService.getCurrentPrivateKey();
        if (privateKeyHex == null) {
            System.out.print("Enter your Private Key (Hex) to sign the transaction: ");
            privateKeyHex = sc.nextLine().trim();
        } else {
            System.out.println("Using Private Key from session...");
        }

        try {
            System.out.println("Processing...");
            String txHash = deliveryService.confirmDelivery(
                assetId, user.getPublicKey(), deliveryStatus, privateKeyHex
            );
            System.out.println("\nSUCCESS: Delivery Confirmed!");
            System.out.println("Tx Hash: " + txHash);
        } catch (Exception e) {
            System.out.println("\nERROR: Failed to confirm delivery.");
            System.out.println("Reason: " + e.getMessage());
        }
    }

    // -- UC-06: Report Damage --------------------------------------------------

    private static void doReportDamage(User user) {
        System.out.println("\n--- Report Damage (UC-06) ---");

        System.out.print("Asset ID: ");
        String assetId = sc.nextLine().trim();

        System.out.print("Damage description: ");
        String description = sc.nextLine().trim();

        String privateKeyHex = AuthService.getCurrentPrivateKey();
        if (privateKeyHex == null) {
            System.out.print("Enter your Private Key (Hex) to sign the transaction: ");
            privateKeyHex = sc.nextLine().trim();
        } else {
            System.out.println("Using Private Key from session...");
        }

        try {
            System.out.println("Processing...");
            String txHash = damageService.reportDamage(
                assetId, user.getPublicKey(), description, privateKeyHex
            );
            System.out.println("\nSUCCESS: Damage Reported!");
            System.out.println("Tx Hash: " + txHash);
        } catch (Exception e) {
            System.out.println("\nERROR: Failed to report damage.");
            System.out.println("Reason: " + e.getMessage());
        }
    }

    // -- UC-09: Get Asset Status -----------------------------------------------

    private static void doGetAssetStatus(User user) {
        System.out.println("\n--- Get Asset Status (UC-09) ---");
        System.out.print("Asset ID: ");
        String assetId = sc.nextLine().trim();

        try {
            ApiClient.AssetStatusResult status = assetQueryService.getAssetStatus(assetId);
            if (status == null) {
                System.out.println("Asset not found.");
                return;
            }
            System.out.println("\nAsset ID:   " + status.assetId());
            System.out.println("Status:     " + status.currentStatus());
            System.out.println("Damaged:    " + status.damaged());
            System.out.println("Holder:     " + status.holderName()
                + " (" + status.currentHolderPK().substring(0, 12) + "...)");
            System.out.println("Sender:     " + status.senderName());
            System.out.println("Receiver:   " + status.receiverName());
            System.out.println("Metadata:   " + status.metadataJson());
            System.out.println("Updated:    " + new Date(status.lastUpdated()));
        } catch (Exception e) {
            System.out.println("\nERROR: " + e.getMessage());
        }
    }

    // -- UC-10: View Audit Trail -----------------------------------------------

    private static void doViewAuditTrail(User user) {
        System.out.println("\n--- View Audit Trail (UC-10) ---");
        System.out.print("Asset ID: ");
        String assetId = sc.nextLine().trim();

        try {
            List<ApiClient.AuditEntryResult> trail = assetQueryService.getAssetTrail(assetId);
            if (trail.isEmpty()) {
                System.out.println("No transactions found for this asset.");
                return;
            }
            System.out.println("\nAudit Trail (" + trail.size() + " entries):");
            for (ApiClient.AuditEntryResult e : trail) {
                System.out.println("---");
                System.out.println("Block:    " + e.blockHeight() + " (seq " + e.sequenceInBlock() + ")");
                System.out.println("Type:     " + e.txType());
                System.out.println("Sender:   " + e.senderName()
                    + " (" + e.senderPK().substring(0, 12) + "...)");
                if (e.receiverPK() != null) {
                    String rName = e.receiverName() != null ? e.receiverName() : "?";
                    System.out.println("Receiver: " + rName
                        + " (" + e.receiverPK().substring(0, 12) + "...)");
                }
                System.out.println("TxHash:   " + e.txHash());
                System.out.println("Time:     " + new Date(e.txTimestamp()));
            }
        } catch (Exception e) {
            System.out.println("\nERROR: " + e.getMessage());
        }
    }

    // -- UC-11: Run Integrity Check --------------------------------------------

    private static void doRunIntegrityCheck(User user) {
        System.out.println("\n--- Run Integrity Check (UC-11) ---");
        try {
            System.out.println("Processing...");
            ApiClient.IntegrityCheckResult r = integrityService.runIntegrityCheck();
            System.out.println("\nResult:         " + r.result());
            System.out.println("Blocks checked: " + r.blocksChecked());
            if (r.mismatchedBlockHeight() != null) {
                System.out.println("Mismatch at:    height " + r.mismatchedBlockHeight());
            }
            if (r.notes() != null) {
                System.out.println("Notes:          " + r.notes());
            }
            System.out.println("Performed at:   " + new Date(r.performedAt()));
        } catch (Exception e) {
            System.out.println("\nERROR: " + e.getMessage());
        }
    }

    // -- UC-12: Manage Users ----------------------------------------------------

    private static void doManageUsers(User user) {
        while (true) {
            // The outer ADMIN menu prints the session-expired message and returns
            // to the main login menu after this nested menu unwinds.
            if (AuthService.getCurrentUser() == null) return;
            System.out.println("\n--- Manage Users (UC-12) ---");
            System.out.println("1. List users");
            System.out.println("2. Update user role");
            System.out.println("3. Update user status");
            System.out.println("0. Back");
            System.out.print("> ");

            String choice = sc.nextLine().trim();
            if (choice.equals("0")) return;
            if (choice.equals("1")) { doListUsers(user); continue; }
            if (choice.equals("2")) { doUpdateUserRole(user); continue; }
            if (choice.equals("3")) { doUpdateUserStatus(user); continue; }
            System.out.println("Invalid option.");
        }
    }

    private static void doListUsers(User user) {
        try {
            List<ApiClient.ManagedUserResult> users =
                userManagementService.listUsers();
            if (users.isEmpty()) {
                System.out.println("No users found.");
                return;
            }
            System.out.println("\nUsers:");
            for (ApiClient.ManagedUserResult u : users) {
                System.out.println("---");
                System.out.println("Name:   " + u.friendlyName());
                System.out.println("User:   " + u.username());
                System.out.println("Role:   " + u.role());
                System.out.println("Status: " + u.accountStatus());
                System.out.println("PK:     " + shortKey(u.publicKey()));
                System.out.println("Joined: " + new Date(u.createdAt()));
            }
        } catch (Exception e) {
            System.out.println("\nERROR: " + e.getMessage());
        }
    }

    private static void doUpdateUserRole(User user) {
        System.out.print("Target public key: ");
        String targetPK = sc.nextLine().trim();

        System.out.println("New role:");
        System.out.println("  1. ADMIN");
        System.out.println("  2. SENDER");
        System.out.println("  3. COURIER");
        System.out.println("  4. RECEIVER");
        System.out.print("> ");
        String role = switch (sc.nextLine().trim()) {
            case "1" -> "ADMIN";
            case "2" -> "SENDER";
            case "3" -> "COURIER";
            case "4" -> "RECEIVER";
            default  -> null;
        };
        if (role == null) {
            System.out.println("Invalid role selection.");
            return;
        }

        try {
            userManagementService.updateUserRole(targetPK, role);
            System.out.println("Role updated.");
        } catch (Exception e) {
            System.out.println("\nERROR: " + e.getMessage());
        }
    }

    private static void doUpdateUserStatus(User user) {
        System.out.print("Target public key: ");
        String targetPK = sc.nextLine().trim();

        System.out.println("New status:");
        System.out.println("  1. ACTIVE");
        System.out.println("  2. SUSPENDED");
        System.out.print("> ");
        String status = switch (sc.nextLine().trim()) {
            case "1" -> "ACTIVE";
            case "2" -> "SUSPENDED";
            default  -> null;
        };
        if (status == null) {
            System.out.println("Invalid status selection.");
            return;
        }

        try {
            userManagementService.updateUserStatus(targetPK, status);
            System.out.println("Status updated.");
        } catch (Exception e) {
            System.out.println("\nERROR: " + e.getMessage());
        }
    }

    private static String shortKey(String publicKey) {
        if (publicKey == null || publicKey.length() <= 16) return String.valueOf(publicKey);
        return publicKey.substring(0, 12) + "...";
    }

    // -- UC-04: Accept Custody -------------------------------------------------

    private static void doAcceptCustody(User user) {
        System.out.println("\n--- Accept Custody (UC-04) ---");

        System.out.print("Asset ID: ");
        String assetId = sc.nextLine().trim();

        System.out.print("Current holder public key: ");
        String fromPK = sc.nextLine().trim();

        String privateKeyHex = AuthService.getCurrentPrivateKey();
        if (privateKeyHex == null) {
            System.out.print("Enter your Private Key (Hex) to sign the transaction: ");
            privateKeyHex = sc.nextLine().trim();
        } else {
            System.out.println("Using Private Key from session...");
        }

        try {
            System.out.println("Processing...");
            String txHash = custodyService.acceptCustody(assetId, fromPK, user.getPublicKey(), privateKeyHex);
            System.out.println("\nSUCCESS: Custody Accepted!");
            System.out.println("Tx Hash: " + txHash);
        } catch (Exception e) {
            System.out.println("\nERROR: Failed to accept custody.");
            System.out.println("Reason: " + e.getMessage());
        }
    }
}
