package servlets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.FilterChain;
import java.lang.reflect.Field;
import org.apache.logging.log4j.ThreadContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import utils.ShepherdLogManager;

class SetupFilterTest {

  /**
   * Force Setup.isInstalled() to return true without a database, so the filter runs the normal
   * installed path (chain.doFilter) rather than redirecting to setup.jsp.
   */
  @BeforeAll
  static void markInstalled() throws Exception {
    setInstalledCache(Boolean.TRUE);
  }

  @AfterAll
  static void resetInstalled() throws Exception {
    setInstalledCache(null);
  }

  @AfterEach
  void clearContext() {
    ThreadContext.clearMap();
  }

  private static void setInstalledCache(Boolean value) throws Exception {
    Field cache = Setup.class.getDeclaredField("installedCached");
    cache.setAccessible(true);
    cache.set(null, value);
  }

  private static MockHttpServletRequest request() {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/doLogin");
    request.setRequestURI("/doLogin");
    return request;
  }

  @Test
  void theRemoteAddressIsClearedAfterARequestThatSetIt() throws Exception {
    SetupFilter filter = new SetupFilter();
    FilterChain chain =
        (req, res) -> ShepherdLogManager.setRequestIp("203.0.113.7", "198.51.100.2");

    filter.doFilter(request(), new MockHttpServletResponse(), chain);

    assertNull(
        ThreadContext.get("RemoteAddress"),
        "the filter must clear RemoteAddress once the request has finished");
  }

  @Test
  void aReusedThreadDoesNotInheritAnEarlierRequestsAddress() throws Exception {
    SetupFilter filter = new SetupFilter();

    // First request on this thread records an address.
    filter.doFilter(
        request(),
        new MockHttpServletResponse(),
        (req, res) -> ShepherdLogManager.setRequestIp("203.0.113.7", "198.51.100.2"));
    assertNull(ThreadContext.get("RemoteAddress"), "address not cleared after the first request");

    // Tomcat reuses the worker thread. A second request that never sets an address must not see the
    // first one. Capture what the chain observes at the moment it runs.
    String[] seenDuringSecondRequest = {"unset"};
    FilterChain secondChain =
        (req, res) -> seenDuringSecondRequest[0] = ThreadContext.get("RemoteAddress");
    filter.doFilter(request(), new MockHttpServletResponse(), secondChain);

    assertNull(
        seenDuringSecondRequest[0],
        "a reused thread leaked the previous request's RemoteAddress into the next request");
    assertNull(ThreadContext.get("RemoteAddress"), "address not cleared after the second request");
  }

  @Test
  void theFilterChainStillRuns() throws Exception {
    SetupFilter filter = new SetupFilter();
    boolean[] chainRan = {false};
    FilterChain chain = (req, res) -> chainRan[0] = true;

    filter.doFilter(request(), new MockHttpServletResponse(), chain);

    assertTrue(chainRan[0], "the installed path must still invoke the filter chain");
  }

  @Test
  void clearRequestContextRemovesOnlyTheAddress() {
    ThreadContext.put("RemoteAddress", "203.0.113.7");
    ThreadContext.put("Other", "keep-me");

    ShepherdLogManager.clearRequestContext();

    assertNull(ThreadContext.get("RemoteAddress"));
    assertEquals("keep-me", ThreadContext.get("Other"), "unrelated context keys must survive");
  }
}
