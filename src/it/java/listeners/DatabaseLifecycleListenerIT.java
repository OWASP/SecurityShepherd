package listeners;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dbProcs.ConnectionPool;
import dbProcs.FileInputProperties;
import dbProcs.MongoDatabase;
import jakarta.servlet.ServletContextEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import org.apache.commons.io.FileUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import testUtils.TestProperties;

/**
 * Integration tests for DatabaseLifecycleListener that require a live database.
 */
public class DatabaseLifecycleListenerIT {

  private static final Logger log = LogManager.getLogger(DatabaseLifecycleListenerIT.class);

  @Mock private ServletContextEvent mockServletContextEvent;

  private DatabaseLifecycleListener listener;

  @BeforeAll
  public static void setupClass() throws IOException {
    TestProperties.setTestPropertiesFileDirectory(log);
    TestProperties.createMysqlResource();
    TestProperties.createMongoResource();

    ConnectionPool.initialize();
    Connection conn = ConnectionPool.getConnection();
    conn.close();
    log.info("Database is available - running integration tests");
    ConnectionPool.reset();
  }

  @BeforeEach
  public void setup() throws IOException {
    MockitoAnnotations.openMocks(this);
    ConnectionPool.reset();
    MongoDatabase.resetInstance();
    TestProperties.createMysqlResource();
    TestProperties.createMongoResource();
    listener = new DatabaseLifecycleListener();
  }

  @AfterEach
  public void removeXxeSolutionFiles() throws IOException {
    FileUtils.deleteQuietly(solutionFile("xxe.lesson.file"));
    FileUtils.deleteQuietly(solutionFile("xxe.challenge.1.file"));
  }

  @Test
  @DisplayName("contextInitialized should initialize the connection pool")
  public void testContextInitialized() {
    assertFalse(
        ConnectionPool.isInitialized(), "Pool should not be initialized before contextInitialized");
    listener.contextInitialized(mockServletContextEvent);
    assertTrue(
        ConnectionPool.isInitialized(), "Pool should be initialized after contextInitialized");
  }

  @Test
  @DisplayName("contextDestroyed should shut down all pools")
  public void testContextDestroyed() {
    listener.contextInitialized(mockServletContextEvent);
    assertTrue(ConnectionPool.isInitialized(), "Pool should be initialized");

    listener.contextDestroyed(mockServletContextEvent);
    assertFalse(
        ConnectionPool.isInitialized(), "Pool should not be initialized after contextDestroyed");
    assertFalse(
        MongoDatabase.isInitialized(), "MongoDB should not be initialized after contextDestroyed");
  }

  private static File solutionFile(String key) throws IOException {
    return new File(FileInputProperties.readPropFileClassLoader("fileSystemKeys.properties", key));
  }
}
