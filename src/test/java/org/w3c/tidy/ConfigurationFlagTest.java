package org.w3c.tidy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

/** {@code Flag.equals} threw an exception for null and for other types in jtidy r938. */
class ConfigurationFlagTest {

  private static Configuration.Flag flag(String name) {
    return new Configuration.Flag(name, null, null);
  }

  @Test
  void equals_comparesTheName() {
    assertEquals(flag("indent"), flag("indent"));
    assertNotEquals(flag("indent"), flag("wrap"));
  }

  @Test
  void equals_isFalseForNullAndOtherTypes() {
    assertNotEquals(null, flag("indent"));
    assertNotEquals("indent", flag("indent"));
    assertEquals(false, flag("indent").equals(null));
    assertEquals(false, flag("indent").equals((Object) "indent"));
  }
}
