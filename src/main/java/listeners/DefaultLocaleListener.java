package listeners;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import java.util.Locale;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Makes English the JVM's default locale when the application starts.
 *
 * <p>The English translations have no language code (text.properties), so when a player picks
 * English, ResourceBundle first looks for the default locale's file. On a server whose own language
 * is, say, Russian, that would show Russian to players who chose English (#1223).
 */
public class DefaultLocaleListener implements ServletContextListener {

  private static final Logger log = LogManager.getLogger(DefaultLocaleListener.class);

  @Override
  public void contextInitialized(ServletContextEvent sce) {
    log.info("Setting the default locale to English, was " + Locale.getDefault());
    Locale.setDefault(Locale.ENGLISH);
  }
}
