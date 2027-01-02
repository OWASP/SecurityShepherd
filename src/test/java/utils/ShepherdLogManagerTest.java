package utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Collectors;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.ThreadContext;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.apache.logging.log4j.message.SimpleMessage;
import org.apache.logging.log4j.util.SortedArrayStringMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ShepherdLogManagerTest {

  @AfterEach
  void clearContext() {
    ThreadContext.clearMap();
  }

  @Test
  void everyLogPatternWritesTheClientAddress() throws Exception {
    Map<String, String> patterns = layoutPatterns();
    assertEquals(2, patterns.size(), "console and rolling appender patterns: " + patterns);

    ShepherdLogManager.setRequestIp("203.0.113.7", "198.51.100.2");
    LogEvent event = eventWithCurrentContext();

    for (Map.Entry<String, String> pattern : patterns.entrySet()) {
      String line =
          PatternLayout.newBuilder().withPattern(pattern.getValue()).build().toSerializable(event);
      assertTrue(
          line.contains("203.0.113.7 from 198.51.100.2"),
          pattern.getKey() + " does not write the client address: " + line);
    }
  }

  private static Map<String, String> layoutPatterns() throws Exception {
    Properties config = new Properties();
    try (InputStream in =
        ShepherdLogManagerTest.class.getClassLoader().getResourceAsStream("log4j2.properties")) {
      config.load(in);
    }
    return config.stringPropertyNames().stream()
        .filter(key -> key.endsWith(".layout.pattern"))
        .collect(Collectors.toMap(key -> key, config::getProperty));
  }

  private static LogEvent eventWithCurrentContext() {
    SortedArrayStringMap context = new SortedArrayStringMap();
    ThreadContext.getImmutableContext().forEach(context::putValue);
    return Log4jLogEvent.newBuilder()
        .setLoggerName(ShepherdLogManagerTest.class.getName())
        .setLevel(Level.DEBUG)
        .setMessage(new SimpleMessage("User 'admin' has logged in"))
        .setContextData(context)
        .build();
  }
}
