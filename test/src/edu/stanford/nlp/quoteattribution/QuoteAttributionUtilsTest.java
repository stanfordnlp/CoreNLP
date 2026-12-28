package edu.stanford.nlp.quoteattribution;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import edu.stanford.nlp.io.RuntimeIOException;

public class QuoteAttributionUtilsTest {

  @Rule
  public TemporaryFolder tempFolder = new TemporaryFolder();

  private String writeCharacters(String... lines) throws IOException {
    File file = tempFolder.newFile();
    Files.write(file.toPath(), Arrays.asList(lines), StandardCharsets.UTF_8);
    return file.getPath();
  }

  private static void checkPerson(Person person, String name, Person.Gender gender, String... aliases) {
    assertEquals(name, person.name);
    assertEquals(gender, person.gender);
    Set<String> expected = new HashSet<>(Arrays.asList(aliases));
    expected.add(name);
    assertEquals(expected, person.aliases);
  }

  @Test
  public void testReadCharacterList() throws IOException {
    List<Person> people = QuoteAttributionUtils.readCharacterList(writeCharacters(
        "Elizabeth Bennet;F;Lizzy;Miss Bennet",
        "Mr. Darcy;M",
        "Zo\u00eb;;Zo"));
    assertEquals(3, people.size());
    checkPerson(people.get(0), "Elizabeth Bennet", Person.Gender.FEMALE, "Lizzy", "Miss Bennet");
    checkPerson(people.get(1), "Mr. Darcy", Person.Gender.MALE);
    checkPerson(people.get(2), "Zo\u00eb", Person.Gender.UNK, "Zo");
  }

  /** Extra whitespace, blank lines, and blank aliases should not matter */
  @Test
  public void testReadCharacterListWhitespace() throws IOException {
    List<Person> people = QuoteAttributionUtils.readCharacterList(writeCharacters(
        "",
        " Elizabeth Bennet ; F ; Lizzy ;; Miss Bennet ; ",
        "  ",
        "Mr. Darcy;",
        ""));
    assertEquals(2, people.size());
    checkPerson(people.get(0), "Elizabeth Bennet", Person.Gender.FEMALE, "Lizzy", "Miss Bennet");
    checkPerson(people.get(1), "Mr. Darcy", Person.Gender.UNK);
  }

  @Test
  public void testReadCharacterListErrors() throws IOException {
    for (String line : new String[]{ "Mr. Darcy", ";M;Darcy" }) {
      String path = writeCharacters("Elizabeth Bennet;F", line);
      IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                                                () -> QuoteAttributionUtils.readCharacterList(path));
      assertTrue(e.getMessage(), e.getMessage().contains("line 2 of " + path));
      assertTrue(e.getMessage(), e.getMessage().contains(line));
    }
    assertThrows(RuntimeIOException.class,
                 () -> QuoteAttributionUtils.readCharacterList(new File(tempFolder.getRoot(), "missing.txt").getPath()));
  }

  /** An alias used by more than one person maps to both of them */
  @Test
  public void testReadPersonMap() throws IOException {
    Map<String, List<Person>> people = QuoteAttributionUtils.readPersonMap(writeCharacters(
        "Elizabeth Bennet;F;Miss Bennet",
        "Jane Bennet;F;Miss Bennet"));
    assertEquals(new HashSet<>(Arrays.asList("Elizabeth Bennet", "Jane Bennet", "Miss Bennet")), people.keySet());
    assertEquals("Jane Bennet", people.get("Jane Bennet").get(0).name);
    assertEquals(2, people.get("Miss Bennet").size());
  }
}
