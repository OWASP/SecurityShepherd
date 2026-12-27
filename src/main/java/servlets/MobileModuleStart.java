package servlets;

import dbProcs.Getter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.io.PrintWriter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.json.JSONObject;
import utils.ShepherdLogManager;

/**
 * Records that an authenticated student has opened a mobile module in the app.
 *
 * <p>{@link MobileFlagGet} will not return a flag for a module until this endpoint has been called
 * for that user/module pair. The Android app calls this automatically when a lesson or challenge
 * fragment becomes visible, so legitimate use is transparent to the student.
 *
 * <p>This two-step requirement (start → get) stops accidental or lazy bulk fetching of flags right
 * after login. It is not a security boundary: start is just an authenticated POST, so a deliberate
 * client can still call start, get and submit without opening or solving the module. The flag is
 * also present on the device by design, so the platform treats mobile scoring as honour-system.
 * {@link MobileFlagSubmit} adds a minimum time between start and a scoring submission ({@link
 * MobileModuleProgress#MIN_SOLVE_MS}) as a further deterrent, but a client that waits it out can
 * still score. A server-side challenge per module would close this and is planned for a later
 * release.
 *
 * <p>{@link MobileModuleFlags#STATIC_KEY_MODULES} (Reverse Engineering) have no flag to fetch, but
 * they are scored by {@link MobileFlagSubmit}, so their start is recorded for the minimum time too.
 *
 * <p>For modules the server doesn't score, this endpoint silently succeeds.
 *
 * <p>Request (POST, application/x-www-form-urlencoded):
 *
 * <pre>
 *   moduleId - Mobile module identifier (e.g. "client_side_injection_lesson")
 * </pre>
 *
 * <p>Authentication via the Shepherd session cookie (JSESSIONID) set during mobile login.
 *
 * <p>Response (application/json):
 *
 * <pre>
 *   {"started":true}   – success (or a module the server doesn't score)
 *   {"error":"..."}    – authentication failure or missing parameters
 * </pre>
 *
 * <p>This file is part of the Security Shepherd Project.
 *
 * <p>The Security Shepherd project is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software Foundation, either
 * version 3 of the License, or (at your option) any later version.
 *
 * <p>You should have received a copy of the GNU General Public License along with the Security
 * Shepherd project. If not, see <http://www.gnu.org/licenses/>.
 *
 * @author Sean Duggan
 */
public class MobileModuleStart extends HttpServlet {

  private static final long serialVersionUID = 1L;
  private static final Logger log = LogManager.getLogger(MobileModuleStart.class);

  public void doPost(HttpServletRequest request, HttpServletResponse response)
      throws ServletException, IOException {
    ShepherdLogManager.setRequestIp(request.getRemoteAddr(), request.getHeader("X-Forwarded-For"));
    log.debug("**** servlets.MobileModuleStart ****");

    response.setCharacterEncoding("UTF-8");
    request.setCharacterEncoding("UTF-8");
    response.setContentType("application/json");

    PrintWriter out = response.getWriter();

    String moduleId = request.getParameter("moduleId");

    if (moduleId == null) {
      response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
      out.write(errorJson("Missing required parameters"));
      return;
    }

    HttpSession ses = request.getSession(false);
    if (!MobileSession.isAuthenticated(ses)) {
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
      out.write(errorJson("Not authenticated"));
      return;
    }

    String userId = (String) ses.getAttribute("userStamp");

    String applicationRoot = getServletContext().getRealPath("");

    // Modules the server doesn't score have nothing to gate or time.
    // Return success immediately so the app does not need special-case handling.
    if (!MobileModuleFlags.BASE_FLAGS.containsKey(moduleId)
        && !MobileModuleFlags.STATIC_KEY_MODULES.contains(moduleId)) {
      JSONObject result = new JSONObject();
      result.put("started", true);
      out.write(result.toString());
      log.debug(
          "Module start: "
              + MobileModuleFlags.sanitize(moduleId)
              + " is not scored by the server, silently accepted");
      return;
    }

    // Must run before moduleGetHash below, which inserts a results row regardless of status.
    MobileModuleGate.Decision gate = MobileModuleGate.check(applicationRoot, moduleId, ses);
    if (gate != MobileModuleGate.Decision.ALLOWED) {
      response.setStatus(HttpServletResponse.SC_FORBIDDEN);
      out.write(errorJson(gate.message()));
      return;
    }

    // Record in-memory for fast gate checks within this server session.
    MobileModuleProgress.recordStart(userId, moduleId);

    // Also ensure a results row exists, which MobileFlagSubmit needs in order to score the module.
    // getModuleAddress is idempotent: it only inserts a results row if one doesn't exist.
    // The flag gate itself reads only the in-memory record above, so after a server restart the
    // app must call this endpoint again before MobileFlagGet will return a flag.
    String dbModuleId = MobileModuleFlags.MODULE_DB_IDS.get(moduleId);
    if (dbModuleId != null) {
      try {
        Getter.getModuleAddress(applicationRoot, dbModuleId, userId);
        log.debug(
            "DB start row ensured for "
                + MobileModuleFlags.sanitize(moduleId)
                + " ("
                + dbModuleId
                + ")");
      } catch (Exception e) {
        // Non-fatal: the in-memory start is already recorded. MobileFlagSubmit creates the
        // results row itself if it is still missing.
        log.warn(
            "DB start record failed for "
                + MobileModuleFlags.sanitize(moduleId)
                + ": "
                + e.toString());
      }
    }

    log.debug(
        "Module start recorded: " + MobileModuleFlags.sanitize(moduleId) + " for userId " + userId);

    JSONObject result = new JSONObject();
    result.put("started", true);
    out.write(result.toString());
    log.debug("**** END MobileModuleStart ****");
  }

  public void doGet(HttpServletRequest request, HttpServletResponse response)
      throws ServletException, IOException {
    response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
  }

  private static String errorJson(String message) {
    JSONObject obj = new JSONObject();
    obj.put("error", message);
    return obj.toString();
  }
}
