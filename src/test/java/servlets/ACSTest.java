package servlets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import dbProcs.Getter;
import jakarta.servlet.ServletContext;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import utils.SamlSso;
import utils.SamlTestSupport;

/** Exercises the ACS servlet with IdP responses, including session creation and rejection. */
public class ACSTest {

  private static SamlTestSupport saml;
  private MockHttpSession authenticatedSession;

  @BeforeAll
  public static void generateKeys() throws Exception {
    saml = new SamlTestSupport();
  }

  @BeforeEach
  public void installClient() throws Exception {
    saml.installClient();
  }

  @AfterEach
  public void uninstallClient() {
    if (authenticatedSession != null && !authenticatedSession.isInvalid()) {
      authenticatedSession.invalidate();
    }
    SamlTestSupport.uninstallClient();
  }

  private static Map<String, List<String>> playerAttributes() {
    Map<String, List<String>> attributes = new LinkedHashMap<>();
    attributes.put("uid", Collections.singletonList("jdoe"));
    attributes.put("displayName", Collections.singletonList("Jane Doe"));
    attributes.put("groups", Arrays.asList("students", "chess-club"));
    return attributes;
  }

  private static MockHttpServletRequest acsPost(String samlResponse) {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/saml/acs");
    request.setScheme("https");
    request.setSecure(true);
    request.setServerName("shepherd.test");
    request.setServerPort(443);
    request.addParameter("SAMLResponse", samlResponse);
    request.setCookies(SamlTestSupport.cookiesFor("/saml/acs"));
    return request;
  }

  private static ACS servlet() {
    ServletContext context = mock(ServletContext.class);
    when(context.getRealPath("")).thenReturn("root");
    ACS servlet = spy(new ACS());
    doReturn(context).when(servlet).getServletContext();
    return servlet;
  }

  @Test
  public void validAssertion_CreatesAuthenticatedSessionAndCsrfCookie() throws Exception {
    String samlResponse =
        saml.signedResponse("user-123", playerAttributes(), saml.idpKeys, saml.idpCert);
    MockHttpServletRequest request = acsPost(samlResponse);
    MockHttpSession oldSession = new MockHttpSession();
    oldSession.setAttribute("lang", "en");
    request.setSession(oldSession);
    MockHttpServletResponse response = new MockHttpServletResponse();

    try (MockedStatic<Getter> getter = mockStatic(Getter.class)) {
      getter
          .when(() -> Getter.authUserSSO("root", null, "Jane Doe", "jdoe", "player"))
          .thenReturn(new String[] {"stamp-123", "Jane Doe", "player", "", "class-1", "false"});

      servlet().doPost(request, response);
      authenticatedSession = (MockHttpSession) request.getSession(false);

      getter.verify(() -> Getter.authUserSSO("root", null, "Jane Doe", "jdoe", "player"));
    }

    assertTrue(oldSession.isInvalid());
    assertEquals("../index.jsp", response.getRedirectedUrl());
    assertEquals("stamp-123", request.getSession(false).getAttribute("userStamp"));
    assertEquals("Jane Doe", request.getSession(false).getAttribute("userName"));
    assertEquals("player", request.getSession(false).getAttribute("userRole"));
    assertEquals("class-1", request.getSession(false).getAttribute("userClass"));
    assertEquals("en", request.getSession(false).getAttribute("lang"));
    assertNotNull(request.getSession(false).getAttribute(SamlSso.PROFILE_SESSION_ATTRIBUTE));
    Cookie token = response.getCookie("token");
    assertNotNull(token);
    assertEquals("/", token.getPath());
    assertTrue(token.getSecure());
    assertFalse(token.getValue().isEmpty());
  }

  @Test
  public void tamperedAssertion_DoesNotAuthenticateOrReplaceSession() throws Exception {
    String signed = saml.signedResponse("user-123", playerAttributes(), saml.idpKeys, saml.idpCert);
    String xml = new String(Base64.getDecoder().decode(signed), StandardCharsets.UTF_8);
    assertTrue(xml.contains("students"));
    String tampered =
        Base64.getEncoder()
            .encodeToString(xml.replace("students", "teachers").getBytes(StandardCharsets.UTF_8));
    MockHttpServletRequest request = acsPost(tampered);
    MockHttpSession session = new MockHttpSession();
    request.setSession(session);
    MockHttpServletResponse response = new MockHttpServletResponse();

    try (MockedStatic<Getter> getter = mockStatic(Getter.class)) {
      servlet().doPost(request, response);
      getter.verifyNoInteractions();
    }

    assertFalse(session.isInvalid());
    assertEquals("../login.jsp", response.getRedirectedUrl());
    assertEquals("Not authenticated", session.getAttribute("loginFailed"));
    assertNull(session.getAttribute("userName"));
    assertNull(response.getCookie("token"));
  }
}
