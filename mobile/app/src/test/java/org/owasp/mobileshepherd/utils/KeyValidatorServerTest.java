package org.owasp.mobileshepherd.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Looper;

import androidx.preference.PreferenceManager;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.concurrent.atomic.AtomicReference;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class KeyValidatorServerTest {

    private static final String RE_LESSON_KEY = "Frozen_Clock_Melts_By_Noon";

    @Test
    public void interpret_okReply_isDecidedByTheServer() {
        assertEquals(KeyValidator.Outcome.CORRECT,
                KeyValidator.interpret(200, "{\"correct\":true}", null).outcome);
        assertEquals(KeyValidator.Outcome.INCORRECT,
                KeyValidator.interpret(200, "{\"correct\":false}", null).outcome);
    }

    @Test
    public void interpret_tooSoon_isRetriedAfterRetryAfter() {
        KeyValidator.ServerReply reply = KeyValidator.interpret(429,
                "{\"correct\":false,\"message\":\"Wait a moment and try again.\"}", "17");

        assertEquals(KeyValidator.Outcome.UNAVAILABLE, reply.outcome);
        assertEquals(17, reply.retryAfterSeconds);
    }

    @Test
    public void interpret_tooSoon_capsAndDefaultsTheWait() {
        assertEquals(KeyValidator.MAX_RETRY_WAIT_SECONDS,
                KeyValidator.interpret(429, "", "3600").retryAfterSeconds);
        assertEquals(5, KeyValidator.interpret(429, "", null).retryAfterSeconds);
        assertEquals(5, KeyValidator.interpret(429, "", "soon").retryAfterSeconds);
    }

    @Test
    public void interpret_serverError_passesOnTheServerMessage() {
        KeyValidator.ServerReply reply = KeyValidator.interpret(403,
                "{\"correct\":false,\"message\":\"Module is not open\"}", null);

        assertEquals(KeyValidator.Outcome.UNAVAILABLE, reply.outcome);
        assertEquals("Module is not open", reply.message);
        assertEquals(0, reply.retryAfterSeconds);
    }

    @Test
    public void interpret_nonJsonError_givesAGenericMessage() {
        KeyValidator.ServerReply reply =
                KeyValidator.interpret(502, "<html>Bad Gateway</html>", null);

        assertEquals(KeyValidator.Outcome.UNAVAILABLE, reply.outcome);
        assertTrue(reply.message.contains("502"));
    }

    @Test
    public void interpret_unparsableOkReply_isNotTreatedAsAnAnswer() {
        assertEquals(KeyValidator.Outcome.UNAVAILABLE,
                KeyValidator.interpret(200, "not json", null).outcome);
    }

    @Test
    public void signedIn_unreachableServer_doesNotFallBackToTheOfflineCheck() throws Exception {
        // A correct RE key used to be reported correct offline when the server couldn't be
        // reached, although nothing was scored.
        Context ctx = RuntimeEnvironment.getApplication();
        PreferenceManager.getDefaultSharedPreferences(ctx).edit()
                .putString("server_preference", "https://127.0.0.1:1")
                .putString("auth_mobile_session_cookie", "JSESSIONID=test")
                .commit();

        KeyValidator.Result result =
                validateAndWait(ctx, KeyValidator.Module.RE_LESSON, RE_LESSON_KEY);

        assertEquals(KeyValidator.Outcome.UNAVAILABLE, result.getOutcome());
        assertNotNull(result.getMessage());
    }

    @Test
    public void offline_moduleWithAHash_isCheckedLocally() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();

        KeyValidator.Result result =
                validateAndWait(ctx, KeyValidator.Module.RE_LESSON, RE_LESSON_KEY);

        assertEquals(KeyValidator.Outcome.CORRECT, result.getOutcome());
        assertNull(result.getMessage());
    }

    @Test
    public void offline_moduleWithoutAHash_asksThePlayerToSignIn() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();

        KeyValidator.Result result =
                validateAndWait(ctx, KeyValidator.Module.SUPPLY_CHAIN_LESSON, "anything");

        assertEquals(KeyValidator.Outcome.UNAVAILABLE, result.getOutcome());
    }

    private static KeyValidator.Result validateAndWait(
            Context ctx, KeyValidator.Module module, String key) throws InterruptedException {
        AtomicReference<KeyValidator.Result> result = new AtomicReference<>();
        KeyValidator.validateKey(ctx, module, key, result::set);
        long deadline = System.currentTimeMillis() + 15_000;
        while (result.get() == null && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(20);
        }
        assertNotNull("validateKey never delivered a result", result.get());
        return result.get();
    }
}
