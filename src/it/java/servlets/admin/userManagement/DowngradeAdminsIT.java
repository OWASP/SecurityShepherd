package servlets.admin.userManagement;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import dbProcs.Getter;
import dbProcs.Setter;
import java.io.IOException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletConfig;
import testUtils.TestProperties;

/** This class just tests the DowngradeAdmin servlet code. */
public class DowngradeAdminsIT {

  private static final Logger log = LogManager.getLogger(DowngradeAdminsIT.class);
  private static String applicationRoot = new String();
  private MockHttpServletRequest request;
  private MockHttpServletResponse response;
  private static String lang = "en_GB";

  /** Creates DB or Restores DB to Factory Defaults before running tests */
  @BeforeAll
  public static void resetDatabase() throws IOException, SQLException {
    TestProperties.setTestPropertiesFileDirectory(log);

    TestProperties.createMysqlResource();

    TestProperties.ensureSchemaReady(log);
    TestProperties.reseedTestData();
  }

  @BeforeEach
  public void setUp() {
    TestProperties.setTestPropertiesFileDirectory(log);
    request = new MockHttpServletRequest();
    response = new MockHttpServletResponse();
  }

  public String doThePost(String csrfToken, String testAdminId) throws Exception {

    int expectedResponseCode = 302;
    String moduleClassName = "DowngradeAdmin";
    log.debug("Creating " + moduleClassName + " Servlet Instance");
    DowngradeAdmin servlet = new DowngradeAdmin();
    servlet.init(new MockServletConfig(moduleClassName));

    // Adding Correct CSRF Token (Token Submitted)
    request.addParameter("csrfToken", csrfToken);
    request.addParameter("admin", testAdminId);

    log.debug("Running doPost");
    servlet.doPost(request, response);

    if (response.getStatus() != expectedResponseCode) {
      fail(
          moduleClassName
              + " Servlet Returned "
              + response.getStatus()
              + " Code. "
              + expectedResponseCode
              + " Expected");
    } else {
      log.debug(expectedResponseCode + " Detected");
      log.debug(
          "Servlet Successful, returning response retrieved: " + response.getContentAsString());
      return (response.getContentAsString());
    }

    return null;
  }

  @Test
  public void testWithUserAuth() throws Exception {
    String userName = "configUserTester";
    String password = userName;
    // Verify / Create user in DB

    TestProperties.verifyTestUser(log, applicationRoot, userName, password);
    // Sign in as Normal User
    log.debug("Signing in as Normal User Through LoginServlet");
    TestProperties.loginDoPost(log, request, response, userName, userName, null, lang);
    log.debug("Login Servlet Complete, Getting CSRF Token");
    if (response.getCookie("token") == null) {
      fail("No CSRF Token Was Returned from Login Servlet");
    }
    String csrfToken = response.getCookie("token").getValue();
    if (csrfToken.isEmpty()) {
      String message = new String("No CSRF token returned from Login Servlet");
      log.fatal(message);
      fail(message);
    } else {
      // Add Cookies from Response to outgoing request
      request.setCookies(response.getCookies());
      String responseBody = doThePost(csrfToken, new String());
      if (responseBody.contains("Please try non administrator functions")) {
        log.debug("No Admin Access Result Received");
      } else {
        String message = "Did not get authorisation error for User accessing Admin Function";
        log.fatal(message);
        fail(message);
      }
    }
  }

  @Test
  public void testWithAdminAuth() throws Exception {
    String userName = "configAdminTester";
    String password = userName;
    // Verify / Create user in DB

    TestProperties.verifyTestAdmin(log, applicationRoot, userName, password);
    // Sign in as Normal User
    log.debug("Signing in as Admin User Through LoginServlet");
    TestProperties.loginDoPost(log, request, response, userName, userName, null, lang);
    log.debug("Login Servlet Complete, Getting CSRF Token");
    if (response.getCookie("token") == null) {
      fail("No CSRF Token Was Returned from Login Servlet");
    }
    String csrfToken = response.getCookie("token").getValue();
    if (csrfToken.isEmpty()) {
      String message = new String("No CSRF token returned from Login Servlet");
      log.fatal(message);
      fail(message);
    } else {
      // Add Cookies from Response to outgoing request
      request.setCookies(response.getCookies());
      String responseBody = doThePost(csrfToken, new String());
      if (responseBody.contains("Admin(s) Not Found")) {
        log.debug("Admin(s) Not Found Message Received");
      } else {
        String message = "Admin user unable to downgrade to player";
        log.fatal(message);
        fail(message);
      }
    }
  }

  @Test
  public void testWithAdminAuthValidUser() throws Exception {
    String userName = "configAdminTester";
    String password = userName;
    // Verify / Create user in DB

    TestProperties.verifyTestAdmin(log, applicationRoot, userName, password);
    // Sign in as Normal User
    log.debug("Signing in as Admin User Through LoginServlet");
    TestProperties.loginDoPost(log, request, response, userName, userName, null, lang);
    log.debug("Login Servlet Complete, Getting CSRF Token");
    if (response.getCookie("token") == null) {
      fail("No CSRF Token Was Returned from Login Servlet");
    }
    String csrfToken = response.getCookie("token").getValue();
    if (csrfToken.isEmpty()) {
      String message = new String("No CSRF token returned from Login Servlet");
      log.fatal(message);
      fail(message);
    } else {
      // Add Cookies from Response to outgoing request
      request.setCookies(response.getCookies());

      String testUsername = "testAdminDowngradeServlet";
      String testuserId = Getter.getUserIdFromName(applicationRoot, testUsername);

      if (testuserId == null || testuserId.isEmpty()) {
        assert (Setter.userCreate(
            applicationRoot,
            null,
            testUsername,
            testUsername,
            "admin",
            testUsername + "@test.com",
            false));
        testuserId = Getter.getUserIdFromName(applicationRoot, testUsername);
      } else {
        Setter.updateUserRole(applicationRoot, testuserId, "admin"); // make sure user is admin, so
        // downgrading makes sense
      }
      assert (testuserId != null && !testuserId.isEmpty());

      String responseBody = doThePost(csrfToken, testuserId);
      if (responseBody.contains("downgraded successfully to player")) {
        log.debug("Admin user downgrade successful Message Received");
      } else {
        String message = "Failed to downgrade admin to player";
        log.fatal(message);
        fail(message);
      }
    }
  }

  @Test
  public void testCsrf() throws Exception {
    String userName = "configAdminTester";
    String password = userName;
    // Verify / Create user in DB

    TestProperties.verifyTestAdmin(log, applicationRoot, userName, password);
    // Sign in as Admin User
    log.debug("Signing in as Admin Through LoginServlet");
    TestProperties.loginDoPost(log, request, response, userName, userName, null, lang);
    log.debug("Login Servlet Complete, Getting CSRF Token");
    if (response.getCookie("token") == null) {
      fail("No CSRF Token Was Returned from Login Servlet");
    }
    String csrfToken = response.getCookie("token").getValue();
    if (csrfToken.isEmpty()) {
      String message = new String("No CSRF token returned from Login Servlet");
      log.fatal(message);
      fail(message);
    } else {
      // Add Cookies from Response to outgoing request
      request.setCookies(response.getCookies());
      String responseBody = doThePost("wrongToken", new String());
      if (responseBody.contains("CSRF Tokens Did Not Match")) {
        log.debug("CSRF Error Occurred");
      } else {
        String message = "CSRF Error Not Detected with Bad CSRF Token";
        log.fatal(message);
        fail(message);
      }
    }
  }

  /** Signs in as the given admin and returns the CSRF token, with the cookies set on request. */
  private String signInAsAdmin(String userName) throws Exception {
    TestProperties.verifyTestAdmin(log, applicationRoot, userName, userName);
    TestProperties.loginDoPost(log, request, response, userName, userName, null, lang);
    if (response.getCookie("token") == null) {
      fail("No CSRF Token Was Returned from Login Servlet");
    }
    request.setCookies(response.getCookies());
    return response.getCookie("token").getValue();
  }

  private static List<String> adminIds() throws SQLException {
    List<String> ids = new ArrayList<>();
    ResultSet admins = Getter.getAdmins(applicationRoot);
    while (admins.next()) {
      ids.add(admins.getString(1));
    }
    return ids;
  }

  @Test
  public void testAdminCannotDowngradeOwnAccount() throws Exception {
    String userName = "selfDowngradeAdmin";
    String csrfToken = signInAsAdmin(userName);
    String userId = Getter.getUserIdFromName(applicationRoot, userName);

    String responseBody = doThePost(csrfToken, userId);

    assertTrue(
        responseBody.contains("You cannot downgrade your own account"),
        "unexpected response: " + responseBody);
    assertTrue(Getter.findAdminById(applicationRoot, userId), "the admin was downgraded");
  }

  @Test
  public void testLastAdminCannotBeDowngraded() throws Exception {
    String userName = "staleSessionAdmin";
    String csrfToken = signInAsAdmin(userName);
    String userId = Getter.getUserIdFromName(applicationRoot, userName);

    String lastAdminName = "lastRemainingAdmin";
    TestProperties.verifyTestAdmin(log, applicationRoot, lastAdminName, lastAdminName);
    String lastAdminId = Getter.getUserIdFromName(applicationRoot, lastAdminName);

    // Leave lastRemainingAdmin as the only admin. The signed-in admin is downgraded too, but keeps
    // admin access until they sign out, as after being downgraded by another admin.
    List<String> others = adminIds();
    others.remove(lastAdminId);
    try {
      for (String other : others) {
        Setter.updateUserRole(applicationRoot, other, "player");
      }
      assertTrue(adminIds().equals(List.of(lastAdminId)), "admins left: " + adminIds());

      String responseBody = doThePost(csrfToken, lastAdminId);

      assertTrue(
          responseBody.contains("You cannot downgrade the last admin"),
          "unexpected response: " + responseBody);
      assertTrue(
          Getter.findAdminById(applicationRoot, lastAdminId), "the last admin was downgraded");
    } finally {
      for (String other : others) {
        Setter.updateUserRole(applicationRoot, other, "admin");
      }
    }
    assertTrue(Getter.findAdminById(applicationRoot, userId));
  }
}
