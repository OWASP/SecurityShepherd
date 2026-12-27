package servlets.module.challenge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import dbProcs.Database;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockServletConfig;
import utils.Validate;

class TranslationKeysTest {

  private MockHttpServletRequest request;
  private MockHttpServletResponse response;
  private MockHttpSession session;

  @BeforeEach
  void setUp() {
    request = new MockHttpServletRequest("POST", "/");
    response = new MockHttpServletResponse();
    session = new MockHttpSession();
    session.setAttribute("userName", "translationTester");
    session.setAttribute("lang", "en");
    request.setSession(session);
  }

  private static String message(String bundle, String key) {
    return ResourceBundle.getBundle(bundle, Locale.ENGLISH).getString(key);
  }

  @Test
  void sqlInjection3DisplaysNoResultsMessage() throws Exception {
    SqlInjection3 servlet = new SqlInjection3();
    servlet.init(new MockServletConfig());
    request.addParameter("theUserName", "noSuchCustomer");

    Connection connection = mock(Connection.class);
    Statement statement = mock(Statement.class);
    ResultSet results = mock(ResultSet.class);

    when(connection.createStatement()).thenReturn(statement);
    when(statement.executeQuery(anyString())).thenReturn(results);
    when(results.next()).thenReturn(false);

    String root = servlet.getServletContext().getRealPath("");

    try (MockedStatic<Validate> validation = mockStatic(Validate.class);
        MockedStatic<Database> database = mockStatic(Database.class)) {
      validation.when(() -> Validate.validateLanguage(session)).thenReturn("en");
      validation.when(() -> Validate.validateSession(session)).thenReturn(true);
      database
          .when(() -> Database.getChallengeConnection(root, "SqlChallengeThree"))
          .thenReturn(connection);

      servlet.doPost(request, response);
    }

    String output = response.getContentAsString();
    assertTrue(
        output.contains(message("i18n.servlets.challenges.sqli.sqli3", "response.noResults")),
        output);
    assertFalse(output.contains(message("i18n.servlets.errors", "error.funky")), output);
  }

  @Test
  void urlAccess2AdminDisplaysFailureMessage() throws Exception {
    UrlAccess2Admin servlet = new UrlAccess2Admin();
    request.addParameter("adminData", "invalid");

    try (MockedStatic<Validate> validation = mockStatic(Validate.class)) {
      validation.when(() -> Validate.validateLanguage(session)).thenReturn("en");
      validation.when(() -> Validate.validateSession(session)).thenReturn(true);

      servlet.doPost(request, response);
    }

    String output = response.getContentAsString();
    assertTrue(
        output.contains(
            message("i18n.servlets.challenges.urlAccess.urlAccess2", "response.failure")),
        output);
    assertTrue(
        output.contains(
            message("i18n.servlets.challenges.urlAccess.urlAccess2", "response.failue.message")),
        output);
    assertFalse(output.contains(message("i18n.servlets.errors", "error.funky")), output);
  }

  @Test
  void xssChallengeTwoDisplaysErrorMessage() throws Exception {
    XssChallengeTwo servlet = new XssChallengeTwo();

    try (MockedStatic<Validate> validation = mockStatic(Validate.class)) {
      validation.when(() -> Validate.validateLanguage(session)).thenReturn("en");
      validation
          .when(() -> Validate.validateSession(session))
          .thenThrow(new IllegalStateException("Simulated request failure"));

      servlet.doPost(request, response);
    }

    String output = response.getContentAsString();
    assertTrue(output.contains(message("i18n.servlets.errors", "error.funky")), output);
  }
}
