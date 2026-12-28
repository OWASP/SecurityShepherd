package utils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.mkammerer.argon2.Argon2;
import de.mkammerer.argon2.Argon2Factory;
import org.junit.jupiter.api.Test;

class PasswordHasherTest {

  @Test
  void hashProducesArgon2id() {
    String hash = PasswordHasher.hash("correct horse battery staple");
    assertTrue(hash.startsWith("$argon2id$"), hash);
  }

  @Test
  void verifyAcceptsArgon2idHash() {
    String hash = PasswordHasher.hash("s3cret");
    assertTrue(PasswordHasher.verify(hash, "s3cret"));
    assertFalse(PasswordHasher.verify(hash, "wrong"));
  }

  @Test
  void verifyAcceptsLegacyArgon2iHash() {
    Argon2 legacy = Argon2Factory.create();
    String hash = legacy.hash(10, 65536, 1, "legacy-password".toCharArray());
    assertTrue(hash.startsWith("$argon2i$"), hash);
    assertTrue(PasswordHasher.verify(hash, "legacy-password"));
    assertTrue(PasswordHasher.isLegacyArgon2i(hash));
    assertFalse(PasswordHasher.isLegacyArgon2i(PasswordHasher.hash("new")));
  }
}
