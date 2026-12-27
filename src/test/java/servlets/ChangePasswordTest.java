package servlets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;

import dbProcs.Getter;
import dbProcs.Setter;
import jakarta.servlet.ServletContext;
import jakarta.servlet.http.Cookie;
import java.sql.SQLException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ChangePasswordTest {

  private static final String USER = "changePasswordTestUser";
  private static final String OLD_PASSWORD = "oldPassword";
  private static final String NEW_PASSWORD = "newPassword";
  private static final String NOT_CHANGED =
      "Your password could not be changed, so your old one still applies. Please try again.";

  private final MockHttpServletRequest request = new MockHttpServletRequest();
  private final MockHttpServletResponse response = new MockHttpServletResponse();

  @BeforeEach
  void setUpRequest() {
    request.getSession().setAttribute("userName", USER);
    request.getSession().setAttribute("userRole", "player");
    request.getSession().setAttribute("userStamp", "stamp");
    request.getSession().setAttribute("ChangePassword", "true");
    request.setCookies(new Cookie("token", "12345"));
    request.setParameter("csrfToken", "12345");
    request.setParameter("currentPassword", OLD_PASSWORD);
    request.setParameter("newPassword", NEW_PASSWORD);
    request.setParameter("passwordConfirmation", NEW_PASSWORD);
  }

  private void changePassword(MockedStatic<Getter> getter) throws Exception {
    getter
        .when(() -> Getter.authUser(any(), eq(USER), eq(OLD_PASSWORD)))
        .thenReturn(new String[] {"stamp", USER, "player", "", "true"});
    ChangePassword servlet = spy(new ChangePassword());
    doReturn(mock(ServletContext.class)).when(servlet).getServletContext();
    servlet.doPost(request, response);
    assertEquals("index.jsp", response.getRedirectedUrl());
  }

  private Object sessionValue(String name) {
    return request.getSession().getAttribute(name);
  }

  @Test
  void updateThatThrows_isReportedToTheUser() throws Exception {
    try (MockedStatic<Getter> getter = mockStatic(Getter.class);
        MockedStatic<Setter> setter = mockStatic(Setter.class)) {
      setter
          .when(() -> Setter.updatePassword(any(), eq(USER), eq(OLD_PASSWORD), eq(NEW_PASSWORD)))
          .thenThrow(new RuntimeException(new SQLException("db down")));

      changePassword(getter);

      assertEquals(NOT_CHANGED, sessionValue("errorMessage"));
      assertEquals("true", sessionValue("ChangePassword"));
    }
  }

  @Test
  void updateThatIsRefused_isReportedToTheUser() throws Exception {
    try (MockedStatic<Getter> getter = mockStatic(Getter.class);
        MockedStatic<Setter> setter = mockStatic(Setter.class)) {
      setter
          .when(() -> Setter.updatePassword(any(), eq(USER), eq(OLD_PASSWORD), eq(NEW_PASSWORD)))
          .thenReturn(false);

      changePassword(getter);

      assertEquals(NOT_CHANGED, sessionValue("errorMessage"));
      assertEquals("true", sessionValue("ChangePassword"));
    }
  }

  @Test
  void updateThatWorks_reportsNoError() throws Exception {
    try (MockedStatic<Getter> getter = mockStatic(Getter.class);
        MockedStatic<Setter> setter = mockStatic(Setter.class)) {
      setter
          .when(() -> Setter.updatePassword(any(), eq(USER), eq(OLD_PASSWORD), eq(NEW_PASSWORD)))
          .thenReturn(true);

      changePassword(getter);

      assertNull(sessionValue("errorMessage"));
      assertEquals("false", sessionValue("ChangePassword"));
    }
  }
}
