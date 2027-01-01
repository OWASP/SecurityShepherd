package servlets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import dbProcs.Getter;
import dbProcs.Setter;
import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServlet;
import java.util.List;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import utils.CountdownHandler;

class MobileModuleStartTest {

  private static final String USER_ID = "stamp-1";
  private static final String STATIC_KEY = "Static_Key_Found_In_The_Apk";

  private MockedStatic<Getter> getter;
  private MockedStatic<Setter> setter;
  private MockedStatic<CountdownHandler> countdown;

  @BeforeEach
  void setUp() {
    MobileModuleProgress.clear();
    getter = mockStatic(Getter.class);
    setter = mockStatic(Setter.class);
    countdown = mockStatic(CountdownHandler.class);
    countdown.when(CountdownHandler::isRunning).thenReturn(true);
    moduleIsOpen(true);
  }

  @AfterEach
  void tearDown() {
    countdown.close();
    setter.close();
    getter.close();
    MobileModuleProgress.clear();
  }

  private void moduleIsOpen(boolean open) {
    getter.when(() -> Getter.isModuleOpen(anyString(), anyString())).thenReturn(open);
  }

  private static MockHttpServletRequest request(String moduleId) {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/");
    request.setParameter("moduleId", moduleId);
    request.getSession().setAttribute("userRole", "player");
    request.getSession().setAttribute("userName", "startTestUser");
    request.getSession().setAttribute("userStamp", USER_ID);
    return request;
  }

  private static <T extends HttpServlet> T withContext(T servlet) {
    ServletContext ctx = mock(ServletContext.class);
    when(ctx.getRealPath("")).thenReturn("root");
    T spied = spy(servlet);
    doReturn(ctx).when(spied).getServletContext();
    return spied;
  }

  private static MockHttpServletResponse start(String moduleId) throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();
    withContext(new MobileModuleStart()).doPost(request(moduleId), response);
    return response;
  }

  private static MockHttpServletResponse submit(String moduleId, String key) throws Exception {
    MockHttpServletRequest request = request(moduleId);
    request.setParameter("flag", key);
    MockHttpServletResponse response = new MockHttpServletResponse();
    withContext(new MobileFlagSubmit()).doPost(request, response);
    return response;
  }

  private void correctKeyRightAfterStart_isTooSoon(String moduleId) throws Exception {
    String dbId = MobileModuleFlags.MODULE_DB_IDS.get(moduleId);
    getter.when(() -> Getter.getModuleKeyType(anyString(), eq(dbId))).thenReturn(true);
    getter.when(() -> Getter.getModuleResult(anyString(), eq(dbId))).thenReturn(STATIC_KEY);

    MockHttpServletResponse started = start(moduleId);
    MockHttpServletResponse submitted = submit(moduleId, STATIC_KEY);

    assertEquals(200, started.getStatus());
    assertTrue(new JSONObject(started.getContentAsString()).getBoolean("started"));
    assertEquals(429, submitted.getStatus());
    assertTrue(Integer.parseInt(submitted.getHeader("Retry-After")) > 0);
    setter.verifyNoInteractions();
  }

  @Test
  void reverseEngineeringLesson_correctKeyRightAfterStart_isTooSoon() throws Exception {
    correctKeyRightAfterStart_isTooSoon("re_lesson");
  }

  @Test
  void reverseEngineeringChallenge_correctKeyRightAfterStart_isTooSoon() throws Exception {
    correctKeyRightAfterStart_isTooSoon("re_challenge_1");
  }

  @Test
  void closedModule_returns403AndRecordsNothing() throws Exception {
    moduleIsOpen(false);

    for (String moduleId : List.of("re_lesson", "re_challenge_1", "ids_lesson")) {
      assertEquals(403, start(moduleId).getStatus(), moduleId);
      assertFalse(MobileModuleProgress.hasStarted(USER_ID, moduleId), moduleId);
    }
    getter.verify(() -> Getter.getModuleAddress(any(), any(), any()), never());
  }

  @Test
  void issuedKeyModule_recordsStart() throws Exception {
    assertEquals(200, start("ids_lesson").getStatus());

    assertTrue(MobileModuleProgress.hasStarted(USER_ID, "ids_lesson"));
  }

  @Test
  void unknownModule_isAcceptedButNotRecorded() throws Exception {
    assertEquals(200, start("no_such_module").getStatus());

    assertFalse(MobileModuleProgress.hasStarted(USER_ID, "no_such_module"));
  }
}
