package org.owasp.mobileshepherd.utils;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONObject;
import org.owasp.mobileshepherd.R;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;

/**
 * Centralized key validation system using SHA-256 hashes.
 * Provides secure client-side validation and supports progress tracking.
 */
public class KeyValidator {

    private static final String TAG = "KeyValidator";

    // Module type constants
    public static final String TYPE_LESSON = "lesson";
    public static final String TYPE_CHALLENGE = "challenge";

    // Module identifiers. Each lesson/challenge PR adds its own entries here.
    public enum Module {
        CLIENT_SIDE_INJECTION_LESSON("client_side_injection_lesson", TYPE_LESSON),
        CLIENT_SIDE_INJECTION_CHALLENGE_1("client_side_injection_challenge_1", TYPE_CHALLENGE),
        CLIENT_SIDE_INJECTION_CHALLENGE_2("client_side_injection_challenge_2", TYPE_CHALLENGE),
        IDS_LESSON("ids_lesson", TYPE_LESSON),
        IDS_CHALLENGE_1("ids_challenge_1", TYPE_CHALLENGE),
        POOR_AUTH_LESSON("poor_auth_lesson", TYPE_LESSON),
        POOR_AUTH_CHALLENGE("poor_auth_challenge", TYPE_CHALLENGE),
        RE_LESSON("re_lesson", TYPE_LESSON),
        RE_CHALLENGE_1("re_challenge_1", TYPE_CHALLENGE),
        INSUFFICIENT_CRYPTO_LESSON("insufficient_crypto_lesson", TYPE_LESSON),
        INSUFFICIENT_CRYPTO_CHALLENGE("insufficient_crypto_challenge", TYPE_CHALLENGE),
        INSECURE_AUTH_LESSON("insecure_auth_lesson", TYPE_LESSON),
        SUPPLY_CHAIN_LESSON("supply_chain_lesson", TYPE_LESSON),
        INPUT_VALIDATION_LESSON("input_validation_lesson", TYPE_LESSON),
        PRIVACY_LESSON("privacy_lesson", TYPE_LESSON),
        SECURITY_MISCONFIG_LESSON("security_misconfig_lesson", TYPE_LESSON),
        SECURITY_MISCONFIG_CHALLENGE_2("security_misconfig_challenge_2", TYPE_CHALLENGE);

        private final String id;
        private final String type;

        Module(String id, String type) {
            this.id = id;
            this.type = type;
        }

        public String getId() {
            return id;
        }

        public String getType() {
            return type;
        }
    }

    // Offline hashes. Modules without an entry require a live server session.
    private static final Map<Module, String> KEY_HASHES = new HashMap<>();

    static {
        KEY_HASHES.put(Module.RE_LESSON,
                "a0c066b9cd89c084709330a943fb6b333d45c932ed613e428bc52078b5722e57");
        KEY_HASHES.put(Module.RE_CHALLENGE_1,
                "f04a272a2d82a0168f44559f9957dc9e028ecb13195c12fce17ac08d4af91deb");
    }

    /**
     * Validates a key submission using SHA-256 hash comparison.
     *
     * @param module The module being validated
     * @param submittedKey The key submitted by the user
     * @return true if the key is correct, false otherwise
     */
    public static boolean validateKey(Module module, String submittedKey) {
        if (submittedKey == null || submittedKey.trim().isEmpty()) {
            return false;
        }

        String expectedHash = KEY_HASHES.get(module);
        if (expectedHash == null) {
            Log.e(TAG, "No hash found for module: " + module.getId());
            return false;
        }

        String submittedHash = sha256(submittedKey.trim());
        boolean isValid = expectedHash.equalsIgnoreCase(submittedHash);

        Log.d(TAG, isValid ? "[OK] Correct key for " + module.getId()
                             : "[FAIL] Incorrect key for " + module.getId());
        return isValid;
    }

    /**
     * Computes SHA-256 hash of the input string.
     *
     * @param input The string to hash
     * @return Hexadecimal representation of the hash
     */
    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));

            // Convert bytes to hex string
            StringBuilder hexString = new StringBuilder();
            for (byte b : hashBytes) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }

            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            Log.e(TAG, "SHA-256 algorithm not available", e);
            return "";
        }
    }

    // -------------------------------------------------------------------------
    // Server-side validation
    // -------------------------------------------------------------------------

    /** How a key submission ended. */
    public enum Outcome {
        /** The key is correct (and, when signed in, the server has recorded it). */
        CORRECT,
        /** The key is wrong. */
        INCORRECT,
        /**
         * The key couldn't be checked: the server was unreachable, refused the request, or there
         * is no way to check this module offline. KeyValidator has already told the player why.
         */
        UNAVAILABLE
    }

    /** The result of a key submission. */
    public static final class Result {
        private final Outcome outcome;
        private final String message;

        Result(Outcome outcome, String message) {
            this.outcome = outcome;
            this.message = message;
        }

        public Outcome getOutcome() {
            return outcome;
        }

        public boolean isCorrect() {
            return outcome == Outcome.CORRECT;
        }

        public boolean isIncorrect() {
            return outcome == Outcome.INCORRECT;
        }

        /** Why the key couldn't be checked; null unless the outcome is UNAVAILABLE. */
        public String getMessage() {
            return message;
        }
    }

    /**
     * Callback interface for asynchronous key validation results.
     *
     * <p>{@link #onResult(Result)} is always invoked on the main (UI) thread. Show the level's
     * "incorrect" feedback only for {@link Outcome#INCORRECT}; for {@link Outcome#UNAVAILABLE}
     * KeyValidator has already shown the reason, so just let the player try again.
     */
    public interface ValidationCallback {
        void onResult(Result result);
    }

    /** Resubmissions after a "too soon" (HTTP 429) reply, before giving up. */
    static final int MAX_RETRIES = 3;
    /** Upper bound on a single wait, whatever Retry-After says. */
    static final int MAX_RETRY_WAIT_SECONDS = 60;

    /** What one server reply means. {@code retryAfterSeconds > 0} means "resubmit later". */
    static final class ServerReply {
        final Outcome outcome;
        final String message;
        final int retryAfterSeconds;

        ServerReply(Outcome outcome, String message, int retryAfterSeconds) {
            this.outcome = outcome;
            this.message = message;
            this.retryAfterSeconds = retryAfterSeconds;
        }
    }

    /**
     * Interprets a /mobileFlagSubmit reply. Only a 200 decides whether the key is right. A 429
     * means the key is correct but arrived before the server's minimum solve time, so it is
     * resubmitted after Retry-After. Anything else means the key couldn't be checked; the
     * server's own message is passed on.
     */
    static ServerReply interpret(int status, String body, String retryAfter) {
        if (status == HttpURLConnection.HTTP_OK) {
            try {
                boolean correct = new JSONObject(body).getBoolean("correct");
                return new ServerReply(correct ? Outcome.CORRECT : Outcome.INCORRECT, null, 0);
            } catch (Exception e) {
                return new ServerReply(Outcome.UNAVAILABLE,
                        "The server sent an unexpected reply. Try again.", 0);
            }
        }
        String message = null;
        try {
            message = new JSONObject(body).optString("message", null);
        } catch (Exception ignored) {
            // Not JSON, e.g. a proxy error page
        }
        if (status == 429) {
            return new ServerReply(Outcome.UNAVAILABLE, message, parseRetryAfter(retryAfter));
        }
        if (message == null || message.isEmpty()) {
            message = "The server couldn't check the key (HTTP " + status + "). Try again.";
        }
        return new ServerReply(Outcome.UNAVAILABLE, message, 0);
    }

    static int parseRetryAfter(String header) {
        int seconds = 5;
        if (header != null) {
            try {
                seconds = Integer.parseInt(header.trim());
            } catch (NumberFormatException ignored) {
                // Keep the default
            }
        }
        return Math.max(1, Math.min(seconds, MAX_RETRY_WAIT_SECONDS));
    }

    /**
     * Validates a key against the configured Shepherd server when a session is active, and
     * against the offline hash otherwise.
     *
     * <p>When signed in, only the server decides: there is no offline fallback, because a key
     * accepted offline is never scored. A correct key sent before the server's minimum solve
     * time is resubmitted automatically after the server's Retry-After.
     *
     * <p>This method is non-blocking. The result is delivered on the main thread via
     * {@code callback}. For {@link Outcome#UNAVAILABLE} a toast explaining why has already been
     * shown.
     *
     * @param context  Context used to read shared preferences and show messages.
     * @param module   The module being validated.
     * @param key      The key string submitted by the student.
     * @param callback Receives the result.
     */
    public static void validateKey(
            Context context,
            Module module,
            String key,
            ValidationCallback callback) {

        final Context appContext = context.getApplicationContext();
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        String serverUrl    = AuthManager.getServerUrl(context);
        String sessionCookie = AuthManager.getMobileSessionCookie(context);

        if (serverUrl.isEmpty() || sessionCookie.isEmpty()) {
            Log.d(TAG, "No server session — offline validation for " + module.getId());
            Result result;
            if (!KEY_HASHES.containsKey(module)) {
                result = new Result(Outcome.UNAVAILABLE,
                        appContext.getString(R.string.key_validation_sign_in_required));
            } else {
                result = new Result(validateKey(module, key) ? Outcome.CORRECT : Outcome.INCORRECT,
                        null);
            }
            mainHandler.post(() -> deliver(appContext, callback, result));
            return;
        }

        final String endpointUrl = serverUrl.replaceAll("/+$", "") + "/mobileFlagSubmit";
        final String moduleId    = module.getId();
        final String trimmedKey = key.trim();

        new Thread(() -> {
            ServerReply reply = null;
            for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
                reply = submitOnce(endpointUrl, sessionCookie, moduleId, trimmedKey);
                if (reply == null) {
                    reply = new ServerReply(Outcome.UNAVAILABLE,
                            appContext.getString(R.string.key_validation_unreachable), 0);
                }
                if (reply.retryAfterSeconds <= 0 || attempt == MAX_RETRIES) {
                    break;
                }
                final int wait = reply.retryAfterSeconds;
                Log.d(TAG, "Correct key for " + moduleId + " sent too soon; resubmitting in "
                        + wait + "s");
                mainHandler.post(() -> Toast.makeText(appContext,
                        appContext.getString(R.string.key_validation_retrying, wait),
                        Toast.LENGTH_LONG).show());
                try {
                    Thread.sleep(wait * 1000L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            String message = reply.message;
            if (reply.outcome == Outcome.UNAVAILABLE && (message == null || message.isEmpty())) {
                message = appContext.getString(R.string.key_validation_try_again);
            }
            final Result result = new Result(reply.outcome,
                    reply.outcome == Outcome.UNAVAILABLE ? message : null);
            Log.d(TAG, "Server validation for " + moduleId + ": " + result.getOutcome());
            mainHandler.post(() -> deliver(appContext, callback, result));
        }).start();
    }

    private static void deliver(Context appContext, ValidationCallback callback, Result result) {
        if (result.getOutcome() == Outcome.UNAVAILABLE) {
            Toast.makeText(appContext, result.getMessage(), Toast.LENGTH_LONG).show();
        }
        callback.onResult(result);
    }

    /** Sends one submission. Returns null when the server can't be reached. */
    private static ServerReply submitOnce(
            String endpointUrl, String sessionCookie, String moduleId, String key) {
        HttpURLConnection conn = null;
        try {
            String body =
                    "moduleId=" + URLEncoder.encode(moduleId, "UTF-8")
                    + "&flag="     + URLEncoder.encode(key, "UTF-8");

            conn = (HttpURLConnection) new URL(endpointUrl).openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(10_000);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            conn.setRequestProperty("Cookie", sessionCookie);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }

            int status = conn.getResponseCode();
            InputStream in = status < 400 ? conn.getInputStream() : conn.getErrorStream();
            StringBuilder sb = new StringBuilder();
            if (in != null) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                }
            }
            return interpret(status, sb.toString(), conn.getHeaderField("Retry-After"));
        } catch (Exception e) {
            Log.e(TAG, "Server validation failed for " + moduleId + ": " + e.getMessage());
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}