package servlets.admin;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.junit.jupiter.api.Test;

/**
 * Checks the Admin menu, the pages it opens and the servlets those pages call against each other.
 * The build doesn't compile JSPs, so a missing page or servlet would only fail when an admin opens
 * it.
 */
public class AdminMenuTest {

  private static final Path WEBAPP = Paths.get("src/main/webapp");

  /** The menu entries in index.jsp load their page with $("#contentDiv").load("admin/...") */
  private static final Pattern MENU_PAGE = Pattern.compile("load\\(\"(admin/[^\"?]+\\.jsp)");

  /** The pages call their servlets with $.ajax({url: "..."}) */
  private static final Pattern SERVLET_CALL = Pattern.compile("url:\\s*\"(\\w+)\"");

  /**
   * The page wrote files that nothing reads (#1165). Setup writes the database settings that the
   * app uses.
   */
  @Test
  public void coreDatabase_CantBeChangedFromTheMenu() throws IOException {
    assertFalse(menuPages().contains("admin/config/setCoreDatabase.jsp"));
    assertFalse(servletsByUrl().containsKey("/changeCoreDatabase"));
  }

  @Test
  public void menu_OpensEveryAdminPage() throws IOException {
    assertEquals(adminPages(), menuPages());
  }

  @Test
  public void adminPages_CallServletsThatExist() throws IOException {
    Map<String, String> servlets = servletsByUrl();
    for (String page : adminPages()) {
      for (String url : findAll(SERVLET_CALL, page)) {
        String servlet = servlets.get("/" + url);
        assertNotNull(servlet, page + " calls /" + url + ", which isn't in web.xml");
        assertDoesNotThrow(() -> Class.forName(servlet), page + " calls /" + url);
      }
    }
  }

  private static Set<String> menuPages() throws IOException {
    return findAll(MENU_PAGE, "index.jsp");
  }

  private static Set<String> adminPages() throws IOException {
    try (Stream<Path> files = Files.walk(WEBAPP.resolve("admin"))) {
      return files
          .filter(file -> file.toString().endsWith(".jsp"))
          .map(file -> WEBAPP.relativize(file).toString().replace('\\', '/'))
          .collect(Collectors.toCollection(TreeSet::new));
    }
  }

  private static Set<String> findAll(Pattern pattern, String page) throws IOException {
    Set<String> found = new TreeSet<>();
    Matcher matcher = pattern.matcher(Files.readString(WEBAPP.resolve(page)));
    while (matcher.find()) {
      found.add(matcher.group(1));
    }
    return found;
  }

  private static Map<String, String> servletsByUrl() throws IOException {
    Document webXml =
        Jsoup.parse(WEBAPP.resolve("WEB-INF/web.xml").toFile(), "UTF-8", "", Parser.xmlParser());
    Map<String, String> classes = new HashMap<>();
    for (Element servlet : webXml.select("servlet")) {
      classes.put(servlet.select("servlet-name").text(), servlet.select("servlet-class").text());
    }
    Map<String, String> byUrl = new HashMap<>();
    for (Element mapping : webXml.select("servlet-mapping")) {
      byUrl.put(
          mapping.select("url-pattern").text(), classes.get(mapping.select("servlet-name").text()));
    }
    return byUrl;
  }
}
