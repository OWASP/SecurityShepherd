# Running Tests

This guide explains how to run the automated test suite for Security Shepherd.

There are two kinds of test:

- **Unit tests**, in `src/test/java/`, need no setup beyond the prerequisites.
- **Integration tests**, in `src/it/java/`, run against real databases, so they need the setup below.

The Android app in `mobile/` is a separate build with its own unit tests. See [The Android App](#the-android-app).

## Prerequisites

- The **To contribute** column of the [prerequisites](getting-started.md#prerequisites): Git, Docker, JDK 17 and Maven 3.9.2 or newer

For the integration tests, you also need:

- Docker running
- Ports 3306 and 27017 free. If you have Security Shepherd running, stop it with `docker compose stop`, which keeps its data.

## Set Up the Integration Tests

Skip this if you only want to run the unit tests. Run these from the project root.

### Step 1: Start a Test Database

```bash
docker run -d --name secshep_test_db -e MARIADB_ROOT_PASSWORD=password -e MARIADB_DATABASE=core -p 127.0.0.1:3306:3306 mariadb:12.3
```

Wait about 15 seconds for it to start. The tests drop and recreate their schemas, so use this container and not a database whose data you want to keep. The password matches `TEST_MYSQL_PASSWORD` in `.env`.

You don't need to start MongoDB. The commands below start it in a container and remove it afterwards.

### Step 2: Let the Tests Reach the Database

The levels' database users can only connect from `localhost`, and connections into a Docker container come from another address. Change that in your copy, as CI does:

```bash
sed -i.bak "s/'@'localhost'/'@'%'/g" src/main/resources/database/moduleSchemas.sql
```

Don't commit this change. [Clean Up](#clean-up) undoes it.

## Run the Tests

A run passed if it ends with `BUILD SUCCESS`.

### Before You Push

Run the unit tests, the formatting check and the integration tests that your change touches. This needs the setup above. List the integration test classes after `-Dit.test`, separated by commas:

```bash
mvn -Pdocker -DmongoDocker verify -Dit.test=XssLessonIT,CsrfLessonIT
```

Pick the classes in `src/it/java/` that test the code you changed, or the servlets that use it. If there are none, run `mvn test` and `mvn spotless:check` instead.

You don't need to run every integration test, which takes much longer. CI runs them all on your pull request. Do run [everything](#everything) if you changed code that most of them use, such as the database layer or the SQL schemas.

### Everything

This needs the setup above, and runs the unit tests, all the integration tests and the formatting check:

```bash
mvn -Pdocker -DmongoDocker verify
```

### Only the Unit Tests

This needs no setup. It doesn't run the integration tests, so it can pass on a change that fails in CI:

```bash
mvn test
```

One class:

```bash
mvn test -Dtest=ValidateTest
```

### Only the Integration Tests

This needs the setup above:

```bash
mvn -Pdocker -DmongoDocker verify -DskipUTs=true
```

One class:

```bash
mvn -Pdocker -DmongoDocker verify -DskipUTs=true -Dit.test=SetupIT
```

### Only the Formatting Check

```bash
mvn spotless:check
```

If it fails, `mvn spotless:apply` fixes the formatting.

## Clean Up

You can keep the setup and run the tests as often as you like. When you've finished, remove the database and undo the change from Step 2:

```bash
docker rm -f -v secshep_test_db
git restore src/main/resources/database/moduleSchemas.sql
rm src/main/resources/database/moduleSchemas.sql.bak
```

`git restore` discards every uncommitted change to `moduleSchemas.sql`. If you are editing that file yourself, change `'@'%'` back to `'@'localhost'` by hand instead.

## The Android App

This needs JDK 17 and the Android SDK, with Android 15 (API level 35) installed. Android Studio includes the SDK. Set `ANDROID_HOME` to the SDK's folder, or open `mobile/` in Android Studio, which sets the path for you.

Run the app's unit tests and build a debug APK from the `mobile` folder:

```bash
./gradlew testDebugUnitTest assembleDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`. The APK is `mobile/app/build/outputs/apk/debug/app-debug.apk`.

The app is vulnerable on purpose, so install it only on an emulator or a test device.

## What CI Runs

Every pull request that changes the code runs these jobs from [`.github/workflows/test.yml`](https://github.com/OWASP/SecurityShepherd/blob/dev/.github/workflows/test.yml). `mobile-app` only runs when `mobile/` changes, and the others when the web app does. [Everything](#everything) covers all but `build` and `mobile-app`:

| CI job | What it checks | Run it locally |
|---|---|---|
| `lint-java` | Java formatting | [Only the Formatting Check](#only-the-formatting-check) |
| `unit-tests` | Unit tests | [Only the Unit Tests](#only-the-unit-tests) |
| `integration-tests` | Integration tests | [Only the Integration Tests](#only-the-integration-tests) |
| `build` | The WAR, the Docker images and the app running in them | [Smoke Testing the Docker Images](#smoke-testing-the-docker-images) |
| `mobile-app` | The Android app's unit tests and debug build | [The Android App](#the-android-app) |

`mobile-app` keeps the debug APK it built for 14 days. To try a pull request's version of the app, download `mobile_debug_apk` from the run's page. It contains whatever code the pull request does, so review the changes first and install it only on an emulator. Each run signs it with a different debug key, so uninstall the previous one first.

## Database Settings

The tests read these from `.env`. An environment variable with the same name overrides the file.

| Variable | Description | Default |
|---|---|---|
| `TEST_MYSQL_HOST` | MariaDB host | `127.0.0.1` |
| `TEST_MYSQL_PORT` | MariaDB port | `3306` |
| `TEST_MYSQL_PASSWORD` | MariaDB root password | `password` |

## Skipped Tests

Some tests are skipped, not failed, when they can't reach the database, so check the `Skipped` count as well as the failures. If more than a few are skipped, check that `secshep_test_db` is running and that its password matches `TEST_MYSQL_PASSWORD`.

## Troubleshooting

### "Access denied for user 'root'"

The database was created with a password that doesn't match `TEST_MYSQL_PASSWORD` in `.env`. Remove it with `docker rm -f -v secshep_test_db` and repeat Step 1.

### "Access denied" for Any Other User

The levels' database users can't connect from outside the container. Do Step 2, then run the tests again.

### "Connection refused"

The database isn't running or hasn't finished starting. Check it with `docker logs secshep_test_db`.

### "Port is already allocated"

Something else is using port 3306 or 27017, usually a running Security Shepherd. Stop it with `docker compose stop`. If a test run was interrupted, its MongoDB container may still be there: remove it with `docker rm -f mongo-1`.

## Smoke Testing the Docker Images

The unit and integration tests run on your own JDK, not in the Docker images. `src/test/scripts/image-smoke-test.sh` runs the app from the images instead. It starts the Tomcat, MariaDB and Mongo images, runs the first-time setup, logs in as `admin`, changes the temporary password, which uses the native Argon2 library in the image, and loads and solves the SQL injection lesson, which uses its own database user. It fails if any of that fails or if Tomcat logs a `SEVERE` error. CI runs it after `docker compose build`.

Run it from the project root after building the images:

```bash
mvn clean install -Pdocker -DskipTests -B
docker compose build
bash src/test/scripts/image-smoke-test.sh
```

The script never builds or pulls an image. It tests the images named by `IMAGE_TOMCAT`, `IMAGE_MARIADB` and `IMAGE_MONGO`, from the environment or from `.env`. It runs as a compose project of its own, with its own containers and volumes, which it removes when it finishes. It uses host ports 18080, 18443, 13307 and 27018, so it can run next to your own `secshep_*` stack. If those ports are taken, set `SMOKE_HTTP_PORT`, `SMOKE_HTTPS_PORT`, `SMOKE_DB_PORT` or `SMOKE_MONGO_PORT`.

## Connection Pool Tests

The connection pool tests (`ConnectionPoolIT`, `DatabaseLifecycleListenerTest`) verify the HikariCP connection pooling implementation. These tests:

- **Require database connectivity** for full coverage
- **Skip gracefully** when database is unavailable
- **Always run** state-management tests that don't need a database

See [Database layer](database-layer.md) for how the connection pools work, and [Configuration](configuration.md#databaseproperties) for their settings.
