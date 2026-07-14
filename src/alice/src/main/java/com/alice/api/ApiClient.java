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
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Thin HTTP client for the alice-api REST API.
 *
 * Set {@code -Dalice.api.baseUrl=http://localhost:8080} or the
 * {@code ALICE_API_BASE_URL} environment variable to use a local API.
 * User and signing-key state is managed by AuthService. The short-lived bearer
 * credential is held only in {@link BearerTokenStore} so every ApiClient instance
 * created by an FXML controller shares the same authenticated API session.
 */
public class ApiClient {

    private static final String DEFAULT_BASE_URL =
        "https://alice-api-ecd6fmexb3csacf5.southeastasia-01.azurewebsites.net";

    private final String baseUrl;

    public ApiClient() {
        this(configuredBaseUrl());
    }

    public ApiClient(String baseUrl) {
        this.baseUrl = normalizeBaseUrl(baseUrl);
    }

    static String configuredBaseUrl() {
        String systemProperty = System.getProperty("alice.api.baseUrl");
        if (systemProperty != null && !systemProperty.isBlank()) {
            return normalizeBaseUrl(systemProperty);
        }
        String environment = System.getenv("ALICE_API_BASE_URL");
        return normalizeBaseUrl(environment == null || environment.isBlank()
            ? DEFAULT_BASE_URL
            : environment);
    }

    static String normalizeBaseUrl(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("API base URL must not be blank");
        }
        String normalized = value.strip();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        URI uri;
        try {
            uri = URI.create(normalized);
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Invalid API base URL: " + value, error);
        }
        if (uri.getHost() == null
                || (!"http".equalsIgnoreCase(uri.getScheme())
                    && !"https".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException(
                "API base URL must be an absolute HTTP(S) URL: " + value);
        }
        return normalized;
    }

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
        HttpResponse<String> res = postPublic(
            "/api/auth/login", GSON.toJson(new Payload(username, password)));

        return switch (res.statusCode()) {
            case 200 -> parseLoginResult(res.body());
            case 401 -> null;
            default  -> throw new IOException(
                "Login failed (" + res.statusCode() + "): " + res.body());
        };
    }

    // -- Register ---------------------------------------------------------------

    /**
     * Registers a new user. Key-pair generation and adaptive password hashing
     * happen server-side; the desktop never hashes or stores the password.
     *
     * @return {@link RegisterResult} on success (includes the one-time private key)
     * @throws IllegalArgumentException on 400 (username already taken)
     * @throws IOException on network failure or unexpected HTTP status
     */
    public RegisterResult register(String username, String password,
                                   String friendlyName, String role) throws IOException {
        record Payload(String username, String password, String friendlyName, String role) {}
        HttpResponse<String> res = postPublic("/api/auth/register",
            GSON.toJson(new Payload(username, password, friendlyName, role)));

        return switch (res.statusCode()) {
            case 200 -> parseRegisterResult(res.body());
            case 400 -> throw new IllegalArgumentException(res.body().strip());
            default  -> throw new IOException(
                "Registration failed (" + res.statusCode() + "): " + res.body());
        };
    }

    private LoginResult parseLoginResult(String body) throws IOException {
        try {
            JsonObject response = GSON.fromJson(body, JsonObject.class);
            // Accept the former flat user shape during a rolling API deployment,
            // but require the new bearer fields before treating login as successful.
            JsonObject user = response.has("user")
                ? response.getAsJsonObject("user")
                : response;
            return new LoginResult(
                user.get("publicKey").getAsString(),
                user.get("username").getAsString(),
                user.get("friendlyName").getAsString(),
                user.get("role").getAsString(),
                response.get("accessToken").getAsString(),
                response.get("expiresAt").getAsLong()
            );
        } catch (RuntimeException error) {
            throw new IOException(
                "Login response is missing required user or bearer-token fields", error);
        }
    }

    private RegisterResult parseRegisterResult(String body) throws IOException {
        try {
            JsonObject response = GSON.fromJson(body, JsonObject.class);
            JsonObject user = response.getAsJsonObject("user");
            return new RegisterResult(
                user.get("publicKey").getAsString(),
                user.get("username").getAsString(),
                user.get("friendlyName").getAsString(),
                user.get("role").getAsString(),
                response.get("privateKey").getAsString(),
                response.get("accessToken").getAsString(),
                response.get("expiresAt").getAsLong()
            );
        } catch (RuntimeException error) {
            throw new IOException(
                "Registration response is missing required user, key, or bearer-token fields",
                error);
        }
    }

    // -- HTTP helpers -----------------------------------------------------------

    private HttpResponse<String> postPublic(String path, String jsonBody) throws IOException {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl + path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
            // 60s allows for Azure SQL auto-pause resume (~30-60s on first connection)
            .timeout(Duration.ofSeconds(60))
            .build();
        return send(request, null);
    }

    private HttpResponse<String> getProtected(String path) throws IOException {
        BearerTokenStore.TokenState token = requireUsableToken();
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl + path))
            .header("Authorization", "Bearer " + token.accessToken())
            .GET()
            .timeout(Duration.ofSeconds(60))
            .build();
        return send(request, token.accessToken());
    }

    private HttpResponse<String> postProtected(String path, String jsonBody) throws IOException {
        BearerTokenStore.TokenState token = requireUsableToken();
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl + path))
            .header("Authorization", "Bearer " + token.accessToken())
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
            .timeout(Duration.ofSeconds(60))
            .build();
        return send(request, token.accessToken());
    }

    private HttpResponse<String> patchProtected(String path, String jsonBody) throws IOException {
        BearerTokenStore.TokenState token = requireUsableToken();
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl + path))
            .header("Authorization", "Bearer " + token.accessToken())
            .header("Content-Type", "application/json")
            .method("PATCH", HttpRequest.BodyPublishers.ofString(jsonBody))
            .timeout(Duration.ofSeconds(60))
            .build();
        return send(request, token.accessToken());
    }

    private HttpResponse<String> send(HttpRequest request, String authenticatedToken)
            throws IOException {
        try {
            HttpResponse<String> response =
                http().send(request, HttpResponse.BodyHandlers.ofString());
            if (authenticatedToken != null && response.statusCode() == 401) {
                if (BearerTokenStore.clearIfCurrent(authenticatedToken)) {
                    BearerTokenStore.notifySessionExpired();
                }
                throw new SessionExpiredException(401, response.body());
            }
            return response;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("HTTP request interrupted", e);
        }
    }

    private BearerTokenStore.TokenState requireUsableToken()
            throws SessionExpiredException {
        BearerTokenStore.TokenState token = BearerTokenStore.snapshot();
        if (token == null) {
            throw new SessionExpiredException(401, "No authenticated API session.");
        }
        if (token.expiresAtEpochSeconds() <= Instant.now().getEpochSecond()) {
            if (BearerTokenStore.clearIfCurrent(token.accessToken())) {
                BearerTokenStore.notifySessionExpired();
            }
            throw new SessionExpiredException(401, "The API session has expired.");
        }
        return token;
    }

    /**
     * Asks the API to revoke the current bearer session without delaying local logout.
     * The caller should clear local state immediately after this method returns.
     */
    public CompletableFuture<Void> logoutAsync() {
        BearerTokenStore.TokenState token = BearerTokenStore.snapshot();
        if (token == null) {
            return CompletableFuture.completedFuture(null);
        }
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(baseUrl + "/api/auth/logout"))
            .header("Authorization", "Bearer " + token.accessToken())
            .POST(HttpRequest.BodyPublishers.noBody())
            .timeout(Duration.ofSeconds(15))
            .build();
        return http().sendAsync(request, HttpResponse.BodyHandlers.discarding())
            .handle((ignoredResponse, ignoredError) -> null);
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    // -- Result types -----------------------------------------------------------

    public record LoginResult(String publicKey, String username,
                              String friendlyName, String role,
                              String accessToken, long expiresAt) {}

    public record RegisterResult(String publicKey, String username,
                                 String friendlyName, String role,
                                 String privateKey, String accessToken,
                                 long expiresAt) {}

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

    public record CustodyContextResult(
        String assetId,
        String currentStatus,
        String currentHolderPK,
        String holderName,
        String senderName,
        String receiverName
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

    public record IntegrityHistoryResult(
        String performedByName,
        int blocksChecked,
        String result,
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

    public AdminDashboardResult getAdminDashboard() throws IOException {
        HttpResponse<String> res = getProtected("/api/admin/dashboard");
        return switch (res.statusCode()) {
            case 200 -> GSON.fromJson(res.body(), AdminDashboardResult.class);
            case 403 -> throw new IOException("Access denied: " + res.body());
            default  -> throw new IOException(
                "Load admin dashboard failed (" + res.statusCode() + "): " + res.body());
        };
    }

    public SenderDashboardResult getSenderDashboard() throws IOException {
        HttpResponse<String> res = getProtected("/api/sender/dashboard");
        return switch (res.statusCode()) {
            case 200 -> GSON.fromJson(res.body(), SenderDashboardResult.class);
            case 403 -> throw new IOException("Access denied: " + res.body());
            default  -> throw new IOException(
                "Load sender dashboard failed (" + res.statusCode() + "): " + res.body());
        };
    }

    public List<SenderShipmentRowResult> getSenderShipments() throws IOException {
        HttpResponse<String> res = getProtected("/api/sender/shipments");
        return switch (res.statusCode()) {
            case 200 -> Arrays.asList(GSON.fromJson(res.body(), SenderShipmentRowResult[].class));
            case 403 -> throw new IOException("Access denied: " + res.body());
            default  -> throw new IOException(
                "Load sender shipments failed (" + res.statusCode() + "): " + res.body());
        };
    }

    public CourierDashboardResult getCourierDashboard() throws IOException {
        HttpResponse<String> res = getProtected("/api/courier/dashboard");
        return switch (res.statusCode()) {
            case 200 -> GSON.fromJson(res.body(), CourierDashboardResult.class);
            case 403 -> throw new IOException("Access denied: " + res.body());
            default  -> throw new IOException(
                "Load courier dashboard failed (" + res.statusCode() + "): " + res.body());
        };
    }

    public ReceiverDashboardResult getReceiverDashboard() throws IOException {
        HttpResponse<String> res = getProtected("/api/receiver/dashboard");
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

        HttpResponse<String> res = postProtected("/api/shipments/initiate", GSON.toJson(p));
        if (res.statusCode() == 200) {
            return true;
        }
        throw new IOException("Initiate shipment failed (" + res.statusCode() + "): " + res.body());
    }

    /** UC-04 pre-transfer lookup for an eligible courier or administrator. */
    public CustodyContextResult getCustodyContext(String assetId)
            throws IOException {
        HttpResponse<String> res = getProtected(
            "/api/shipments/custody/context/" + encode(assetId));
        return switch (res.statusCode()) {
            case 200 -> GSON.fromJson(res.body(), CustodyContextResult.class);
            case 404 -> null;
            case 403 -> throw new IOException("Access denied: " + res.body());
            case 409 -> throw new IOException("Custody unavailable: " + res.body());
            default  -> throw new IOException(
                "Load custody context failed (" + res.statusCode() + "): " + res.body());
        };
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

        HttpResponse<String> res = postProtected(
            "/api/shipments/custody/accept", GSON.toJson(p));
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

        HttpResponse<String> res = postProtected(
            "/api/shipments/damage/report", GSON.toJson(p));
        if (res.statusCode() == 200) {
            return res.body();
        }
        throw new IOException("Report damage failed (" + res.statusCode() + "): " + res.body());
    }

    // -- UC-09: Get Asset Status ------------------------------------------------

    public AssetStatusResult getAssetStatus(String assetId) throws IOException {
        HttpResponse<String> res = getProtected(
            "/api/shipments/" + encode(assetId) + "/status");
        return switch (res.statusCode()) {
            case 200  -> GSON.fromJson(res.body(), AssetStatusResult.class);
            case 404  -> null;
            case 403  -> throw new IOException("Access denied: " + res.body());
            default   -> throw new IOException(
                "Get asset status failed (" + res.statusCode() + "): " + res.body());
        };
    }

    // -- UC-10: View Audit Trail ------------------------------------------------

    public List<AuditEntryResult> getAssetTrail(String assetId) throws IOException {
        HttpResponse<String> res = getProtected(
            "/api/shipments/" + encode(assetId) + "/trail");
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

        HttpResponse<String> res = postProtected(
            "/api/shipments/delivery/confirm", GSON.toJson(p));
        if (res.statusCode() == 200) {
            return res.body();
        }
        throw new IOException("Confirm delivery failed (" + res.statusCode() + "): " + res.body());
    }

    // -- UC-11: Run Integrity Check ---------------------------------------------

    public IntegrityCheckResult runIntegrityCheck() throws IOException {
        HttpResponse<String> res = postProtected("/api/integrity/check", "");
        return switch (res.statusCode()) {
            case 200  -> GSON.fromJson(res.body(), IntegrityCheckResult.class);
            case 403  -> throw new IOException("Access denied: " + res.body());
            default   -> throw new IOException(
                "Integrity check failed (" + res.statusCode() + "): " + res.body());
        };
    }

    public List<IntegrityHistoryResult> getIntegrityHistory() throws IOException {
        HttpResponse<String> res = getProtected("/api/integrity/history");
        return switch (res.statusCode()) {
            case 200 -> Arrays.asList(GSON.fromJson(res.body(), IntegrityHistoryResult[].class));
            case 400 -> throw new IllegalArgumentException(res.body().strip());
            case 403 -> throw new IOException("Access denied: " + res.body());
            default  -> throw new IOException(
                "Load integrity history failed (" + res.statusCode() + "): " + res.body());
        };
    }

    // -- UC-12: Manage Users ----------------------------------------------------

    public List<ManagedUserResult> listUsers() throws IOException {
        // Use public directory endpoint - available to all authenticated users
        HttpResponse<String> res = getProtected("/api/directory");
        return switch (res.statusCode()) {
            case 200 -> Arrays.asList(GSON.fromJson(res.body(), ManagedUserResult[].class));
            case 403 -> throw new IOException("Access denied: " + res.body());
            default  -> throw new IOException(
                "List users failed (" + res.statusCode() + "): " + res.body());
        };
    }

    public void updateUserRole(String targetPublicKey, String role) throws IOException {
        record Payload(String targetPublicKey, String role) {}
        HttpResponse<String> res = patchProtected("/api/admin/users/role",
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

    public void updateUserStatus(String targetPublicKey, String accountStatus)
            throws IOException {
        record Payload(String targetPublicKey, String accountStatus) {}
        HttpResponse<String> res = patchProtected("/api/admin/users/status",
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
