package servlets.module;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dbProcs.Database;
import dbProcs.Getter;
import dbProcs.GetterIT;
import dbProcs.Setter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletConfig;
import testUtils.TestProperties;
import utils.Hash;

public class FeedbackSubmitIT {

  private static final Logger log = LogManager.getLogger(FeedbackSubmitIT.class);
  private static final String lang = "en_GB";
  private static final String applicationRoot = "";
  // Insecure Data Storage lesson
  private static final String moduleId = "53a53a66cb3bf3e4c665c442425ca90e29536edd";

  @BeforeAll
  public static void resetDatabase() throws Exception {
    TestProperties.setTestPropertiesFileDirectory(log);
    TestProperties.createMysqlResource();
    TestProperties.ensureSchemaReady(log);
    TestProperties.reseedTestData();
  }

  @Test
  public void completingAModuleThroughFeedbackResetsTheWrongKeyCount() throws Exception {
    String userName = "feedbackBadSubmission";
    GetterIT.verifyTestUser(applicationRoot, userName, userName);
    assertTrue(Setter.openAllModules(applicationRoot, false), "could not open all modules");

    MockHttpServletRequest request = new MockHttpServletRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();
    TestProperties.loginDoPost(log, request, response, userName, userName, null, lang);
    assertNotNull(response.getCookie("token"), "no CSRF token from the login servlet");
    String csrfToken = response.getCookie("token").getValue();
    String userId = (String) request.getSession().getAttribute("userStamp");

    assertFalse(Getter.getModuleAddress(applicationRoot, moduleId, userId).isEmpty());
    for (int i = 0; i < 5; i++) {
      Setter.incrementBadSubmission(applicationRoot, userId);
    }
    assertEquals(5, badSubmissionCount(userId));

    String solutionKey = Getter.getModuleResult(applicationRoot, moduleId);
    if (!Getter.getModuleKeyType(applicationRoot, moduleId)) {
      solutionKey = Hash.generateUserSolutionKeyOnly(solutionKey, userName);
    }

    MockHttpServletRequest feedback = new MockHttpServletRequest();
    MockHttpServletResponse feedbackResponse = new MockHttpServletResponse();
    feedback.setSession(request.getSession());
    feedback.setCookies(response.getCookies());
    feedback.addParameter("csrfToken", csrfToken);
    feedback.addParameter("moduleId", moduleId);
    feedback.addParameter("solutionKey", solutionKey);
    feedback.addParameter("before", "1");
    feedback.addParameter("after", "1");
    feedback.addParameter("difficulty", "1");
    feedback.addParameter("extra", "feedback");

    FeedbackSubmit servlet = new FeedbackSubmit();
    servlet.init(new MockServletConfig("FeedbackSubmit"));
    servlet.doPost(feedback, feedbackResponse);

    String body = feedbackResponse.getContentAsString();
    assertTrue(body.contains("completed! Congratulations."), "module not completed: " + body);
    assertEquals(0, badSubmissionCount(userId), "wrong-key count after completing via feedback");
  }

  private static int badSubmissionCount(String userId) throws Exception {
    try (Connection conn = Database.getCoreConnection(applicationRoot);
        PreparedStatement stmt =
            conn.prepareStatement("SELECT badSubmissionCount FROM users WHERE userId = ?")) {
      stmt.setString(1, userId);
      try (ResultSet rs = stmt.executeQuery()) {
        assertTrue(rs.next(), "no user row for " + userId);
        return rs.getInt(1);
      }
    }
  }
}
