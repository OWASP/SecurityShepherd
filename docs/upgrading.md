# Upgrading

This page is for operators of a Docker installation: how to rebuild the images with the latest updates, and how to move an existing installation to Security Shepherd 4.0.0.

Back up first, as described in [Backups and restore](backups.md).

## Building an up-to-date image

When the Tomcat image is built, it installs the Ubuntu security updates released since its base image was published. Docker caches the base image and that build step, so rebuilding with `docker compose up --build` can reuse an old base image and old packages. To build an image with the latest updates, rebuild it without the cache and recreate the container. Maven needs JDK 17 or newer, as the [prerequisites](getting-started.md#prerequisites) explain.

```bash
mvn -Pdocker clean package -DskipTests
docker compose build --pull --no-cache web
docker compose up -d
```

## Upgrading to 4.0.0

Security Shepherd 4.0.0 runs on Tomcat 11 and MariaDB 12.3. An existing Docker installation needs three extra steps: letting MariaDB upgrade the `data` volume, recreating Tomcat's `conf` volume, and updating the mobile levels in the database. Do them in this order. Before you start, read about [MongoDB 8.0](#mongodb-80) and [the new time zone](#the-default-time-zone-is-now-utc) below, which may need changes too.

### 1. Back up the database

The database image now runs MariaDB 12.3 (long-term support) instead of 10.6, which is no longer supported. The `data` volume is kept. On its first start, `MARIADB_AUTO_UPGRADE=1` in `docker-compose.yml` upgrades the volume's system tables, after taking a backup of them inside the volume.

Back up your data before rebuilding anyway, because a volume can't be moved back to 10.6 once 12.3 has opened it. Run this while the old container is still up. The dump holds every user's password hash, so keep it outside the repository and readable by you only:

```bash
BACKUP_DIR="$HOME/shepherd-db-backup"
mkdir -p "$BACKUP_DIR" && chmod 700 "$BACKUP_DIR"
(umask 077 && docker exec secshep_mariadb sh -c \
  'export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"; exec mysqldump -uroot --all-databases --routines --events' \
  > "$BACKUP_DIR/shepherd-db-backup.sql")
```

### 2. Recreate the `conf` volume

Tomcat's `conf` directory lives in the `conf` Docker volume, and Docker only copies the image's files into a volume when the volume is first created. An existing installation would therefore start Tomcat 11 with its old Tomcat 9 or 10.1 `server.xml` and `web.xml`, so the volume has to be recreated. Database data is in the separate `data` and `mongodata` volumes, so it's kept.

The `conf` volume also holds the TLS keystore and the `database.properties` and `mongo.properties` connection settings, so **back it up first**:

```bash
docker compose down
# The volume is named <project>_conf; check with: docker volume ls
# The archive holds the TLS private key and database password. Keep it outside the repository
# (the repository root is the Docker build context) and readable by you only
BACKUP_DIR="$HOME/shepherd-conf-backup"
mkdir -p "$BACKUP_DIR" && chmod 700 "$BACKUP_DIR"
docker run --rm -v securityshepherd_conf:/conf -v "$BACKUP_DIR":/backup alpine sh -c \
  'umask 077 && touch /backup/shepherd-conf-backup.tgz && chmod 600 /backup/shepherd-conf-backup.tgz \
   && tar czf /backup/shepherd-conf-backup.tgz -C /conf .'
docker volume rm securityshepherd_conf
mvn -Pdocker clean package -DskipTests
# --pull and --no-cache pick up the latest base image and Ubuntu security updates
docker compose build --pull --no-cache web
# Detached, so the databases keep running while you restore files below
docker compose up -d --build
```

The new volume starts from the image: a newly generated keystore, and connection settings taken from `.env`. If you had customised either, copy just those files back from the backup. Leave `server.xml` and `web.xml` alone, because they're the Tomcat 11 versions.

```bash
BACKUP_DIR="$HOME/shepherd-conf-backup"
# Connection settings changed through the setup page:
docker run --rm -v securityshepherd_conf:/conf -v "$BACKUP_DIR":/backup alpine \
  tar xzf /backup/shepherd-conf-backup.tgz -C /conf ./database.properties ./mongo.properties
# Your own TLS certificate: restore the keystore file named by TLS_KEYSTORE_FILE, and make sure
# TLS_KEYSTORE_PASS and ALIAS in .env match it
docker run --rm -v securityshepherd_conf:/conf -v "$BACKUP_DIR":/backup alpine \
  tar xzf /backup/shepherd-conf-backup.tgz -C /conf ./<your keystore file>
docker compose restart web
```

If you had hand-edited the old `server.xml` or `web.xml` (custom connectors, ports, ciphers and so on), re-apply those edits to the new Tomcat 11 files, using the backup as a reference. Don't copy the old files back.

### 3. Update the mobile levels

Do this even if you don't use the mobile app. Your database still lists mobile levels that no longer exist, and if any of them is open, the home page fails to load for everyone.

Run these two scripts from the repository folder, in this order, while the containers are up:

```bash
# Remove the mobile levels that no longer exist, and rename the ones that stay
docker exec -i secshep_mariadb sh -c \
  'export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"; exec mariadb --skip-ssl -uroot' \
  < src/main/resources/database/updatev3_1_mobilemodules.sql
# Update the flags of the ones that stay, so they match the mobile app
docker exec -i secshep_mariadb sh -c \
  'export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"; exec mariadb --skip-ssl -uroot' \
  < src/main/resources/database/updatev4_mobile_modules.sql
```

They print nothing when they work, and are safe to run more than once. The first one also deletes players' results and medals for the levels it removes.

The scripts don't add the mobile levels that are new in 4.0.0, so an upgraded installation has nine of the 17. To get all of them, set up a new installation.

### 4. Check it, then clean up

Log in, open a lesson, and check the scoreboard. Then delete `$HOME/shepherd-conf-backup` and `$HOME/shepherd-db-backup`, or move them somewhere safe. On Linux hosts the archives are owned by root, but you can still delete them because you own the directories.

### MongoDB 8.0

The MongoDB image now runs MongoDB 8.0 instead of MongoDB 4.1, an unsupported development release. MongoDB 8.0 can't open a MongoDB 4.1 data directory: the `mongo` container exits on start with `UPGRADE PROBLEM: Found an invalid featureCompatibilityVersion document`. The `mongodata` volume only holds the NoSQL challenge's seed data, which the image recreates on first start, so remove the volume instead of upgrading it. Players' progress and scores are kept in MariaDB and aren't affected. On x86-64 hosts, MongoDB 5.0 and later also need a CPU with AVX support, which some older machines and virtual machines lack. If you run MongoDB yourself, use 8.0.37 or later on Linux kernel 6.19 or newer: 8.0.21 to 8.0.36 exit on startup there, and earlier 8.0 releases can crash and corrupt data ([SERVER-121912](https://jira.mongodb.org/browse/SERVER-121912)).

```bash
docker compose down
# The volume is named <project>_mongodata; check with: docker volume ls
docker volume rm securityshepherd_mongodata
mvn -Pdocker clean package -DskipTests
docker compose up -d --build
```

### The default time zone is now UTC

The database, Tomcat and MongoDB containers run in the time zone set by `TZ` in `.env`, which is now `UTC` by default. Database timestamps (suspensions, level start and finish times) are stored in this zone without an offset, and the CTF start, lock and end times stored in the `settings` table are interpreted in it too. To change these event times, update the database and restart Tomcat as described in [Event times](configuration.md#event-times).

Unless you changed `TZ`, your environment moves to UTC the next time you run `docker compose up`. To keep the old behaviour, set `TZ=Europe/Dublin` in `.env`. Otherwise:

- Times stored during Irish summer time read an hour later than they happened. Winter times are unchanged.
- Suspensions stored during summer time also end an hour later. A player whose suspension ended less than an hour before the switch can be locked out again until that hour has passed.
- A CTF schedule that is already set is read as UTC: re-enter the times, or keep your old `TZ` until the event is over.

## From the 3.1 virtual machine or a manual installation

The 3.1 virtual machine and the manual installation packs aren't maintained for 4.0.0, and there's no tested way to move their data across. Set up a new Docker installation as described in [Getting started](getting-started.md), then create the classes and players again.
