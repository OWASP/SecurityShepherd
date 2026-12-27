package utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.Properties;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.apache.logging.log4j.message.SimpleMessage;
import org.junit.jupiter.api.Test;

class LogPatternTest {

  private static Properties log4jProperties() throws Exception {
    Properties properties = new Properties();
    try (InputStream in = LogPatternTest.class.getResourceAsStream("/log4j2.properties")) {
      assertNotNull(in, "log4j2.properties must be on the classpath");
      properties.load(in);
    }
    return properties;
  }

  private static String format(String pattern, String message) {
    PatternLayout layout = PatternLayout.newBuilder().setPattern(pattern).build();
    LogEvent event =
        Log4jLogEvent.newBuilder()
            .setLoggerName("dbProcs.Getter")
            .setLevel(Level.DEBUG)
            .setMessage(new SimpleMessage(message))
            .build();
    return layout.toSerializable(event);
  }

  @Test
  void lineBreaksInMessageDoNotForgeExtraLogLines() throws Exception {
    Properties properties = log4jProperties();
    String forged =
        "nobody\nDEBUG  @ 27 Dec 09:59:59,999 exec-7 dbProcs.Getter"
            + " - User 'admin' has logged in";
    String forgedCrLf = forged.replace("\n", "\r\n");

    for (String key :
        new String[] {"appender.console.layout.pattern", "appender.rolling.layout.pattern"}) {
      String pattern = properties.getProperty(key);
      assertNotNull(pattern, key + " must be configured");

      for (String message : new String[] {forged, forgedCrLf}) {
        String formatted = format(pattern, message);
        String withoutTerminator = formatted.stripTrailing();
        assertFalse(
            withoutTerminator.contains("\n") || withoutTerminator.contains("\r"),
            () -> key + " let a message forge a second log line: " + formatted);
        assertEquals(1, withoutTerminator.lines().count());
        assertTrue(
            withoutTerminator.contains("\\n") || withoutTerminator.contains("\\r\\n"),
            () -> key + " should escape the line break, got: " + formatted);
      }
    }
  }
}
