package listeners;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DefaultLocaleListenerTest {

  private Locale serverDefault;

  @BeforeEach
  void rememberDefault() {
    serverDefault = Locale.getDefault();
    ResourceBundle.clearCache();
  }

  @AfterEach
  void restoreDefault() {
    Locale.setDefault(serverDefault);
    ResourceBundle.clearCache();
  }

  @Test
  void englishIsShownInEnglishOnARussianServer() {
    Locale.setDefault(new Locale("ru", "RU"));

    new DefaultLocaleListener().contextInitialized(null);

    assertEquals(Locale.ENGLISH, Locale.getDefault());
    ResourceBundle bundle = ResourceBundle.getBundle("i18n.text", new Locale("en"));
    assertEquals("Get Next Challenge", bundle.getString("getter.button.nextChallenge"));
  }
}
