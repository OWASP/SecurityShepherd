package utils;

import de.mkammerer.argon2.Argon2;
import de.mkammerer.argon2.Argon2Factory;

/**
 * Argon2 password hashing and verification helpers.
 *
 * <p>New hashes use Argon2id. Verification selects the Argon2 variant from the stored hash prefix
 * so existing Argon2i hashes remain usable while they are upgraded after a successful login.
 */
public final class PasswordHasher {
  private static final int ITERATIONS = 10;
  private static final int MEMORY_KIB = 65536;
  private static final int PARALLELISM = 1;
  private static final String ARGON2I_PREFIX = "$argon2i$";
  private static final String ARGON2ID_PREFIX = "$argon2id$";

  private PasswordHasher() {}

  /** Hash a new password with Argon2id. */
  public static String hash(String password) {
    return Argon2Factory.create(Argon2Factory.Argon2Types.ARGON2id)
        .hash(ITERATIONS, MEMORY_KIB, PARALLELISM, password.toCharArray());
  }

  /** Verify a password against an Argon2i or Argon2id hash from the database. */
  public static boolean verify(String storedHash, String password) {
    if (storedHash == null || storedHash.isEmpty()) {
      return false;
    }
    return argon2For(storedHash).verify(storedHash, password.toCharArray());
  }

  /** True when the stored hash was produced by the legacy Argon2i default. */
  public static boolean isLegacyArgon2i(String storedHash) {
    return storedHash != null && storedHash.startsWith(ARGON2I_PREFIX);
  }

  private static Argon2 argon2For(String storedHash) {
    if (storedHash.startsWith(ARGON2I_PREFIX)) {
      return Argon2Factory.create(Argon2Factory.Argon2Types.ARGON2i);
    }
    if (storedHash.startsWith(ARGON2ID_PREFIX)) {
      return Argon2Factory.create(Argon2Factory.Argon2Types.ARGON2id);
    }
    return Argon2Factory.create();
  }
}
