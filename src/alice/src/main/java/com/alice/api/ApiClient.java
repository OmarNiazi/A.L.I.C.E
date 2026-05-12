package com.alice.api; // API Client for A.L.I.C.E.

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Thin HTTP client for the alice-api REST API.
 *
 * Change BASE_URL to "http://localhost:8080" to hit a locally running instance.
 * All methods are stateless - session state (currentUser) is managed by AuthService.
 */
public class ApiClient {

    /** Base URL of the deployed alice-api. Swap for http://localhost:8080 in local dev. */
    private static final String BASE_URL =
        "https://alice-api-ecd6fmexb3csacf5.southeastasia-01.azurewebsites.net";

    // Lazy singleton - defers HttpClient construction until the first real network call.
    // Static init of HttpClient requires a loopback socket (WEPoll/NIO pipe) that is
    // unavailable in some Windows test environments, breaking subclass-based mocks.
    private static volatile HttpClient HTTP;
    private static HttpClient http() {
        if (HTTP == null) {
            synchronized (ApiClient.class) {
                if (HTTP == null) {
                    HTTP = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(30))
                        .build();
                }
            }
        }
        return HTTP;
    }

    private static final Gson GSON = new Gson();

    // -- Login ------------------------------------------------------------------

    /**
     * Authenticates a user.
     *
     * @return {@link LoginResult} on success, {@code null} on 401 (bad credentials)
     * @throws IOException on network failure or unexpected HTTP status
     */
    public LoginResult login(String username, String password) throws IOException {
        record Payload(String username, String password) {}
        HttpResponse<String> res = post("/api/auth/login", GSON.toJson(new Payload(username, password)));

        return switch (res.statusCode()) {
            case 200 -> {
                JsonObject j = GSON.fromJson(res.body(), JsonObject.class);
                yield new LoginResult(
                    j.get("publicKey").getAsString(),
                    j.get("username").getAsString(),
                    j.get("friendlyName").getAsString(),
                    j.get("role").getAsString()
                );
            }
            case 401 -> null;
            default  -> throw new IOException(
                "Login failed (" + res.statusCode() + "): " + res.body());
        };
    }

    // -- Register ---------------------------------------------------------------

    /**
     * Registers a new user. Key-pair generation and password hashing happen server-side.
     *
     * @return {@link RegisterResult} on success (includes the one-time private key)
     * @throws IllegalArgumentException on 400 (username already taken)
     * @throws IOException on network failure or unexpected HTTP status
     */
    public RegisterResult register(String username, String password,
                                   String friendlyName, String role) throws IOException {
        record Payload(String username, String password, String friendlyName, String role) {}
        HttpResponse<String> res = post("/api/auth/register",
            GSON.toJson(new Payload(username, password, friendlyName, role)));

        return switch (res.statusCode()) {
            case 200 -> {
                JsonObject j = GSON.fromJson(res.body(), JsonObject.class);
                JsonObject u = j.getAsJsonObject("user");
                yield new RegisterResult(
                    u.get("publicKey").getAsString(),
                    u.get("username").getAsString(),
                    u.get("friendlyName").getAsString(),
                    u.get("role").getAsString(),
                    j.get("privateKey").getAsString()
                );
            }
            case 400 -> throw new IllegalArgumentException(res.body().strip());
            default  -> throw new IOException(
                "Registration failed (" + res.statusCode() + "): " + res.body());
        };
    }

    // -- HTTP helpers -----------------------------------------------------------

    private HttpResponse<String> post(String path, String jsonBody) throws IOException {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(BASE_URL + path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
            // 60s allows for Azure SQL auto-pause resume (~30-60s on first connection)
            .timeout(Duration.ofSeconds(60))
            .build();
        try {
            return http().send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("HTTP request interrupted", e);
        }
    }

    private HttpResponse<String> get(String path) throws IOException {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(BASE_URL + path))
            .GET()
            .timeout(Duration.ofSeconds(60))
            .build();
        try {
            return http().send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("HTTP request interrupted", e);
        }
    }

    private HttpResponse<String> patch(String path, String jsonBody) throws IOException {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(BASE_URL + path))
            .header("Content-Type", "application/json")
            .method("PATCH", HttpRequest.BodyPublishers.ofString(jsonBody))
            .timeout(Duration.ofSeconds(60))
            .build();
        try {
            return http().send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("HTTP request interrupted", e);
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    // -- Result types -----------------------------------------------------------

    public record LoginResult(String publicKey, String username,
                              String friendlyName, String role) {}

    public record RegisterResult(String publicKey, String username,
                                 String friendlyName, String role,
                                 String privateKey) {}

    public record AssetStatusResult(
        String assetId,
        String currentStatus,
        boolean damaged,
        String currentHolderPK,
        String holderName,
        String senderPK,
        String senderName,
        String receiverPK,
        String receiverName,
        String metadataJson,
        long genesisTimestamp,
        long lastUpdated
    ) {}

    public record AuditEntryResult(
        String assetId,
        long txId,
        int blockHeight,
        int sequenceInBlock,
        String txType,
        long txTimestamp,
        String senderPK, String senderName,
        String receiverPK, String receiverName,
        String signature, String txHash,
        String blockHash, long blockTimestamp
    ) {}

    public record IntegrityCheckResult(
        String result,
        int blocksChecked,
        Integer mismatchedBlockHeight,
        String notes,
        long performedAt
    ) {}

    public record ManagedUserResult(
        String publicKey,
        String username,
        String friendlyName,
        String role,
        String accountStatus,
        long createdAt
    ) {}

    public record AdminDashboardResult(
        int blockHeight,
        int blocksToday,
        int activeAssets,
        int inTransitAssets,
        int deliveredAssets,
        int registeredUsers,
        int adminUsers,
        String lastIntegrityResult,
        int lastIntegrityBlocks,
        long lastIntegrityAt,
        int pendingDamageReports,
        String databaseName,
        List<DashboardLedgerResult> recentLedger,
        List<DashboardBlockResult> chainTip
    ) {}

    public record DashboardLedgerResult(
        int blockHeight,
        String txType,
        String assetId,
        String senderName,
        String receiverName,
        long txTimestamp,
        String status,
        String txHash,
        String blockHash
    ) {}

    public record DashboardBlockResult(
        int blockHeight,
        String blockHash,
        long blockTimestamp
    ) {}

    public record SenderShipmentRowResult(
        String assetId,
        String receiverName,
        String currentHolderName,
        String currentStatus,
        long genesisTimestamp,
        int blockHeight
    ) {}

    public record SenderDashboardResult(
        int totalShipments,
        int inTransitCount,
        int deliveredCount,
        int damageReportCount,
        String damageReportAssetId,
        int awaitingAcceptanceCount,
        int signedTxCount,
        List<SenderShipmentRowResult> recentShipments
    ) {}

    public record CourierPackageRowResult(
        String assetId,
        String senderName,
        String receiverName,
        String currentStatus,
        long lastUpdated,
        int blockHeight
    ) {}

    public record CourierDashboardResult(
        int heldCount,
        int pickupReadyCount,
        int deliveryTotalCount,
        int damagedCount,
        String latestDamagedAssetId,
        List<CourierPackageRowResult> recentPackages
    ) {}

    public record ReceiverPackageRowResult(
        String assetId,
        String senderName,
        String currentHolderName,
        String currentStatus,
        long lastUpdated,
        int blockHeight
    ) {}

    public record ReceiverDashboardResult(
        int incomingCount,
        int inTransitCount,
        int deliveredCount,
        int damagedCount,
        int awaitingDeliveryCount,
        List<ReceiverPackageRowResult> recentPackages
    ) {}

    public AdminDashboardResult getAdminDashboard(String callerPK) throws IOException {
        HttpResponse<String> res = get("/api/admin/dashboard?callerPK=" + encode(callerPK));
        return switch (res.statusCode()) {
            case 200 -> GSON.fromJson(res.body(), AdminDashboardResult.class);
            case 403 -> throw new IOException("Access denied: " + res.body());
            default  -> throw new IOException(
                "Load admin dashboard failed (" + res.statusCode() + "): " + res.body());
        };
    }

    public SenderDashboardResult getSenderDashboard(String callerPK) throws IOException {
        HttpResponse<String> res = get("/api/sender/dashboard?callerPK=" + encode(callerPK));
        return switch (res.statusCode()) {
            case 200 -> GSON.fromJson(res.body(), SenderDashboardResult.class);
            case 403 -> throw new IOException("Access denied: " + res.body());
            default  -> throw new IOException(
                "Load sender dashboard failed (" + res.statusCode() + "): " + res.body());
        };
    }

    public CourierDashboardResult getCourierDashboard(String callerPK) throws IOException {
        HttpResponse<String> res = get("/api/courier/dashboard?callerPK=" + encode(callerPK));
        return switch (res.statusCode()) {
            case 200 -> GSON.fromJson(res.body(), CourierDashboardResult.class);
            case 403 -> throw new IOException("Access denied: " + res.body());
            default  -> throw new IOException(
                "Load courier dashboard failed (" + res.statusCode() + "): " + res.body());
        };
    }

    public ReceiverDashboardResult getReceiverDashboard(String callerPK) throws IOException {
        HttpResponse<String> res = get("/api/receiver/dashboard?callerPK=" + encode(callerPK));
        return switch (res.statusCode()) {
            case 200 -> GSON.fromJson(res.body(), ReceiverDashboardResult.class);
            case 403 -> throw new IOException("Access denied: " + res.body());
            default  -> throw new IOException(
                "Load receiver dashboard failed (" + res.statusCode() + "): " + res.body());
        };
    }

    // -- Shipments --------------------------------------------------------------

    /**
     * UC-03: Initiate Shipment.
     */
    public boolean initiateShipment(com.alice.blockchain.InitiateTransaction tx, String metadataJson) throws IOException {
        record Payload(String assetId, String senderPK, String receiverPK, String metadataJson, long timestamp, String signature, String payload) {}

        Payload p = new Payload(
            tx.getAssetId(),
            tx.getSenderPK(),
            tx.getReceiverPK(),
            tx.getMetadataJson(),
            tx.getTimestamp(),
            tx.getSignature(),
            tx.formatPayload()
        );

        HttpResponse<String> res = post("/api/shipments/initiate", GSON.toJson(p));
        if (res.statusCode() == 200) {
            return true;
        }
        throw new IOException("Initiate shipment failed (" + res.statusCode() + "): " + res.body());
    }

    /**
     * UC-04: Accept Custody.
     *
     * @return the txHash persisted by the API
     * @throws IOException on non-200 response or network failure
     */
    public String acceptCustody(com.alice.blockchain.CustodyTransferTransaction tx) throws IOException {
        record Payload(String assetId, String fromPK, String toPK, long timestamp, String signature, String payload) {}

        Payload p = new Payload(
            tx.getAssetId(),
            tx.getFromPK(),
            tx.getToPK(),
            tx.getTimestamp(),
            tx.getSignature(),
            tx.formatPayload()
        );

        HttpResponse<String> res = post("/api/shipments/custody/accept", GSON.toJson(p));
        if (res.statusCode() == 200) {
            return res.body();
        }
        throw new IOException("Accept custody failed (" + res.statusCode() + "): " + res.body());
    }

    /**
     * UC-06: Report Damage.
     *
     * @return the txHash persisted by the API
     * @throws IOException on non-200 response or network failure
     */
    public String reportDamage(com.alice.blockchain.DamageReportTransaction tx) throws IOException {
        record Payload(String assetId, String reporterPK, String damageDescription,
                       long timestamp, String signature, String payload) {}

        Payload p = new Payload(
            tx.getAssetId(),
            tx.getReporterPK(),
            tx.getDamageDescription(),
            tx.getTimestamp(),
            tx.getSignature(),
            tx.formatPayload()
        );

        HttpResponse<String> res = post("/api/shipments/damage/report", GSON.toJson(p));
        if (res.statusCode() == 200) {
            return res.body();
        }
        throw new IOException("Report damage failed (" + res.statusCode() + "): " + res.body());
    }

    // -- UC-09: Get Asset Status ------------------------------------------------

    public AssetStatusResult getAssetStatus(String assetId, String callerPK) throws IOException {
        HttpResponse<String> res = get("/api/shipments/" + assetId + "/status?callerPK=" + callerPK);
        return switch (res.statusCode()) {
            case 200  -> GSON.fromJson(res.body(), AssetStatusResult.class);
            case 404  -> null;
            case 403  -> throw new IOException("Access denied: " + res.body());
            default   -> throw new IOException(
                "Get asset status failed (" + res.statusCode() + "): " + res.body());
        };
    }

    // -- UC-10: View Audit Trail ------------------------------------------------

    public List<AuditEntryResult> getAssetTrail(String assetId, String callerPK) throws IOException {
        HttpResponse<String> res = get("/api/shipments/" + assetId + "/trail?callerPK=" + callerPK);
        return switch (res.statusCode()) {
            case 200  -> Arrays.asList(GSON.fromJson(res.body(), AuditEntryResult[].class));
            case 404  -> Collections.emptyList();
            case 403  -> throw new IOException("Access denied: " + res.body());
            default   -> throw new IOException(
                "Get asset trail failed (" + res.statusCode() + "): " + res.body());
        };
    }

    /**
     * UC-05: Confirm Delivery.
     *
     * @return the txHash persisted by the API
     * @throws IOException on non-200 response or network failure
     */
    public String confirmDelivery(com.alice.blockchain.DeliveryTransaction tx) throws IOException {
        record Payload(String assetId, String receiverPK, String deliveryStatus,
                       long timestamp, String signature, String payload) {}

        Payload p = new Payload(
            tx.getAssetId(),
            tx.getReceiverPK(),
            tx.getDeliveryStatus(),
            tx.getTimestamp(),
            tx.getSignature(),
            tx.formatPayload()
        );

        HttpResponse<String> res = post("/api/shipments/delivery/confirm", GSON.toJson(p));
        if (res.statusCode() == 200) {
            return res.body();
        }
        throw new IOException("Confirm delivery failed (" + res.statusCode() + "): " + res.body());
    }

    // -- UC-11: Run Integrity Check ---------------------------------------------

    public IntegrityCheckResult runIntegrityCheck(String callerPK) throws IOException {
        HttpResponse<String> res = post("/api/integrity/check?callerPK=" + callerPK, "");
        return switch (res.statusCode()) {
            case 200  -> GSON.fromJson(res.body(), IntegrityCheckResult.class);
            case 403  -> throw new IOException("Access denied: " + res.body());
            default   -> throw new IOException(
                "Integrity check failed (" + res.statusCode() + "): " + res.body());
        };
    }

    // -- UC-12: Manage Users ----------------------------------------------------

    public List<ManagedUserResult> listUsers(String callerPK) throws IOException {
        // Use public directory endpoint - available to all authenticated users
        HttpResponse<String> res = get("/api/directory?callerPK=" + encode(callerPK));
        return switch (res.statusCode()) {
            case 200 -> Arrays.asList(GSON.fromJson(res.body(), ManagedUserResult[].class));
            case 403 -> throw new IOException("Access denied: " + res.body());
            default  -> throw new IOException(
                "List users failed (" + res.statusCode() + "): " + res.body());
        };
    }

    public void updateUserRole(String callerPK, String targetPublicKey, String role) throws IOException {
        record Payload(String targetPublicKey, String role) {}
        HttpResponse<String> res = patch("/api/admin/users/role?callerPK=" + encode(callerPK),
            GSON.toJson(new Payload(targetPublicKey, role)));
        switch (res.statusCode()) {
            case 200 -> { return; }
            case 400 -> throw new IllegalArgumentException(res.body().strip());
            case 403 -> throw new IOException("Access denied: " + res.body());
            case 404 -> throw new IOException("User not found: " + targetPublicKey);
            default  -> throw new IOException(
                "Update user role failed (" + res.statusCode() + "): " + res.body());
        }
    }

    public void updateUserStatus(String callerPK, String targetPublicKey,
                                 String accountStatus) throws IOException {
        record Payload(String targetPublicKey, String accountStatus) {}
        HttpResponse<String> res = patch("/api/admin/users/status?callerPK=" + encode(callerPK),
            GSON.toJson(new Payload(targetPublicKey, accountStatus)));
        switch (res.statusCode()) {
            case 200 -> { return; }
            case 400 -> throw new IllegalArgumentException(res.body().strip());
            case 403 -> throw new IOException("Access denied: " + res.body());
            case 404 -> throw new IOException("User not found: " + targetPublicKey);
            default  -> throw new IOException(
                "Update user status failed (" + res.statusCode() + "): " + res.body());
        }
    }
}
