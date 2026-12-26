package dbProcs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class SetterMobileCategoriesTest {

  /** Mobile module categories in the INSERT INTO modules rows of coreSchema.sql. */
  private static Set<String> schemaMobileCategories() throws Exception {
    String schema;
    try (InputStream in =
        SetterMobileCategoriesTest.class.getResourceAsStream("/database/coreSchema.sql")) {
      schema = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    // moduleId, moduleName, moduleNameLangPointer, moduleType, moduleCategory, ...
    Pattern row =
        Pattern.compile(
            "^INSERT INTO modules .*?VALUES \\('[^']*', '[^']*', '[^']*', '[^']*', '(Mobile [^']*)'",
            Pattern.MULTILINE);
    Set<String> categories = new TreeSet<>();
    Matcher m = row.matcher(schema);
    while (m.find()) {
      categories.add(m.group(1));
    }
    return categories;
  }

  private static Set<String> clauseCategories() {
    Set<String> categories = new TreeSet<>();
    Matcher m =
        Pattern.compile("moduleCategory = '([^']*)'")
            .matcher(Setter.mobileModuleCategoryHardcodedWhereClause);
    while (m.find()) {
      categories.add(m.group(1));
    }
    return categories;
  }

  @Test
  void openMobileLevelsOnly_coversExactlyTheMobileCategoriesInTheSchema() throws Exception {
    Set<String> schema = schemaMobileCategories();
    assertFalse(schema.isEmpty(), "no mobile categories found in coreSchema.sql");

    assertEquals(schema, clauseCategories());
  }
}
