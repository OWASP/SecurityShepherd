package servlets.module.challenge;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dbProcs.ConnectionPool;
import dbProcs.Database;
import dbProcs.Getter;
import java.io.IOException;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletConfig;
import testUtils.TestProperties;

/**
 * Verifies that login renders the bank form with only one free connection and when four concurrent
 * logins share a three-connection pool. Also checks that {@link
 * DirectObjectBankLogin#getAccountBalance} returns its connection even when it throws.
 *
 * <p>Each challenge schema has its own pool capped at 3 connections with a short acquire timeout.
 * If a failed call leaked its connection, the pool would be exhausted by the fourth call and that
 * call would fail with a pool timeout instead of the expected "No Rows Found" SQLException.
 */
public class DirectObjectBankPoolLeakIT {

  private static final Logger log = LogManager.getLogger(DirectObjectBankPoolLeakIT.class);
  private static final String applicationRoot = "";
  private static final String nonexistentAccount = "pool_leak_nonexistent_account";

  /** Comfortably above the 3-connection challenge pool cap, so a per-call leak cannot go unseen. */
  private static final int CALLS = 10;

  private static boolean databaseAvailable = false;

  @BeforeAll
  public static void setup() throws IOException, SQLException {
    TestProperties.setTestPropertiesFileDirectory(log);
    TestProperties.createMysqlResource();
    TestProperties.ensureSchemaReady(log);
    TestProperties.reseedTestData();
    try {
      ConnectionPool.initialize();
      Getter.getClassCount(applicationRoot);
      databaseAvailable = ConnectionPool.isInitialized();
    } catch (Exception e) {
      log.warn("Database not available for DirectObjectBankPoolLeakIT: {}", e.getMessage());
      databaseAvailable = false;
    }
  }

  @AfterAll
  public static void cleanup() {
    ConnectionPool.shutdown();
  }

  private void requireDatabase() {
    assumeTrue(databaseAvailable, "Database not available");
  }

  private MockHttpServletRequest createLoginRequest() throws SQLException {
    String holder = "bank-" + UUID.randomUUID();
    String password = "test-password";
    try (Connection conn = Database.getChallengeConnection(applicationRoot, "directObjectBank");
        CallableStatement create = conn.prepareCall("CALL createAccount(?, ?)")) {
      create.setString(1, holder);
      create.setString(2, password);
      create.execute();
    }

    MockHttpServletRequest request = new MockHttpServletRequest();
    request.getSession().setAttribute("userRole", "player");
    request.getSession().setAttribute("userName", holder);
    request.setParameter("accountHolder", holder);
    request.setParameter("accountPass", password);
    return request;
  }

  @Test
  public void concurrentLoginsRenderBankFormBeyondPoolCapacity() throws Exception {
    requireDatabase();

    DirectObjectBankLogin login = new DirectObjectBankLogin();
    login.init(new MockServletConfig());
    int count = 4;
    CountDownLatch ready = new CountDownLatch(count);
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(count);
    List<Executable> checks = new ArrayList<>();
    try {
      for (int i = 0; i < count; i++) {
        MockHttpServletRequest request = createLoginRequest();
        Future<String> result =
            executor.submit(
                () -> {
                  MockHttpServletResponse response = new MockHttpServletResponse();
                  ready.countDown();
                  if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new TimeoutException("Timed out waiting for login start");
                  }
                  login.doPost(request, response);
                  return response.getContentAsString();
                });
        checks.add(
            () -> {
              String body = result.get(15, TimeUnit.SECONDS);
              assertTrue(body.contains("currentAccountNumber"), "Expected bank form, got " + body);
            });
      }
      assertTrue(ready.await(10, TimeUnit.SECONDS), "Login workers did not become ready");
      start.countDown();
      assertAll(checks);
    } finally {
      executor.shutdownNow();
      executor.awaitTermination(5, TimeUnit.SECONDS);
    }
  }

  @Test
  public void loginRendersBankFormWithOneConnectionAvailable() throws Exception {
    requireDatabase();

    DirectObjectBankLogin login = new DirectObjectBankLogin();
    login.init(new MockServletConfig());
    MockHttpServletRequest request = createLoginRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();

    // Leave one of the three connections for both authentication and the balance lookup.
    try (Connection first = Database.getChallengeConnection(applicationRoot, "directObjectBank");
        Connection second = Database.getChallengeConnection(applicationRoot, "directObjectBank")) {
      login.doPost(request, response);
    }

    assertNotNull(request.getSession().getAttribute("directObjectBankAccount"));
    String body = response.getContentAsString();
    assertTrue(body.contains("currentAccountNumber"), "Expected bank form, got " + body);
  }

  /**
   * The calls are serial, so a non-leaking pool hands the same connection back every time. Each
   * call must fail with the "No Rows Found" SQLException thrown by getAccountBalance itself, not
   * with a pool timeout.
   */
  @Test
  public void repeatedFailedBalanceLookupDoesNotExhaustChallengePool() {
    requireDatabase();

    for (int i = 0; i < CALLS; i++) {
      final int call = i + 1;
      SQLException thrown =
          assertThrows(
              SQLException.class,
              () -> DirectObjectBankLogin.getAccountBalance(nonexistentAccount, applicationRoot),
              "Call " + call + " should fail with the expected SQLException");
      assertNotNull(thrown.getMessage(), "Call " + call + " threw an SQLException with no message");
      assertTrue(
          thrown.getMessage().contains("No Rows Found"),
          "Call "
              + call
              + " failed for the wrong reason (a pool timeout means a connection leaked): "
              + thrown.getMessage());
    }
  }
}
