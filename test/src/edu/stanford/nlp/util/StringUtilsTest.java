package edu.stanford.nlp.util;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

public class StringUtilsTest {

  @Test
  public void testTr() {
    Assertions.assertEquals(StringUtils.tr("chris", "irs", "mop"), "chomp");
  }

  @Test
  public void testGetBaseNameNoSuffix() {
    Assertions.assertEquals(StringUtils.getBaseName("/u/wcmac/foo.txt"), "foo.txt");
  }

  @Test
  public void testGetBaseNameEmptySuffix() {
    Assertions.assertEquals(StringUtils.getBaseName("/u/wcmac/foo.txt", ""), "foo.txt");
  }

  @Test
  public void testGetBaseNameDotTxtSuffix() {
    Assertions.assertEquals(StringUtils.getBaseName("/u/wcmac/foo.txt", ".txt"), "foo");
  }

  @Test
  public void testGetBaseNamePdfSuffix() {
    Assertions.assertEquals(StringUtils.getBaseName("/u/wcmac/foo.txt", ".pdf"), "foo.txt");
  }

  @Test
  public void testArgsToProperties() {
    Properties p1 = new Properties();
    p1.setProperty("fred", "-2");
    p1.setProperty("", "joe");
    Properties p2 = new Properties();
    p2.setProperty("fred", "true");
    p2.setProperty("2", "joe");
    Map<String, Integer> argNums = new HashMap<>();
    argNums.put("fred", 1);
    Assertions.assertEquals(p2, StringUtils.argsToProperties("-fred", "-2", "joe"));
    Assertions.assertEquals(StringUtils.argsToProperties(new String[]{"-fred", "-2", "joe"}, argNums), p1);
  }

  @Test
  public void testValueSplit() {
    List<String> vals1 = StringUtils.valueSplit("arg(a,b),foo(d,e,f)", "[a-z]*(?:\\([^)]*\\))?", "\\s*,\\s*");
    List<String> ans1 = Arrays.asList("arg(a,b)", "foo(d,e,f)");
    Assertions.assertEquals(ans1, vals1, "Split failed");
    vals1 = StringUtils.valueSplit("arg(a,b) , foo(d,e,f) , ", "[a-z]*(?:\\([^)]*\\))?", "\\s*,\\s*");
    Assertions.assertEquals(ans1, vals1, "Split failed");
    vals1 = StringUtils.valueSplit(",arg(a,b),foo(d,e,f)", "[a-z]*(?:\\([^)]*\\))?", "\\s*,\\s*");
    List<String> ans2 = Arrays.asList("", "arg(a,b)", "foo(d,e,f)");
    Assertions.assertEquals(ans2, vals1, "Split failed");
    List<String> vals3 = StringUtils.valueSplit("\"quoted,comma\",\"with \\\"\\\" quote\" , \"stuff\",or not,quoted,",
                                                "\"(?:[^\"\\\\]+|\\\\\")*\"|[^,\"]+", "\\s*,\\s*");
    List<String> ans3 = Arrays.asList("\"quoted,comma\"", "\"with \\\"\\\" quote\"", "\"stuff\"", "or not", "quoted");
    Assertions.assertEquals(ans3, vals3, "Split failed");
  }

  @Test
  public void testLongestCommonSubstring() {
    Assertions.assertEquals(12, StringUtils.longestCommonSubstring("Jo3seph Smarr!", "Joseph R Smarr"));
    Assertions.assertEquals(12, StringUtils.longestCommonSubstring("Joseph R Smarr", "Jo3seph Smarr!"));
  }

  @Test
  public void testEditDistance() {
    // test insert
    Assertions.assertEquals(4, StringUtils.editDistance("Hi!", "Hi you!"));
    Assertions.assertEquals(5, StringUtils.editDistance("Hi!", "Hi you!?"));
    Assertions.assertEquals(1, StringUtils.editDistance("sdf", "asdf"));
    Assertions.assertEquals(1, StringUtils.editDistance("asd", "asdf"));
    // test delete
    Assertions.assertEquals(4, StringUtils.editDistance("Hi you!", "Hi!"));
    Assertions.assertEquals(5, StringUtils.editDistance("Hi you!?", "Hi!"));
    Assertions.assertEquals(1, StringUtils.editDistance("asdf", "asd"));
    Assertions.assertEquals(1, StringUtils.editDistance("asdf", "sdf"));
    // test modification
    Assertions.assertEquals(3, StringUtils.editDistance("Hi you!", "Hi Sir!"));
    Assertions.assertEquals(5, StringUtils.editDistance("Hi you!", "Hi Sir!!!"));
    // test transposition
    Assertions.assertEquals(2, StringUtils.editDistance("hello", "hlelo"));
    Assertions.assertEquals(2, StringUtils.editDistance("asdf", "adsf"));
    Assertions.assertEquals(2, StringUtils.editDistance("asdf", "sadf"));
    Assertions.assertEquals(2, StringUtils.editDistance("asdf", "asfd"));
    // test empty
    Assertions.assertEquals(0, StringUtils.editDistance("", ""));
    Assertions.assertEquals(3, StringUtils.editDistance("", "bar"));
    Assertions.assertEquals(3, StringUtils.editDistance("foo", ""));
  }

  @Test
  public void testSplitOnChar() {
    Assertions.assertEquals(3, StringUtils.splitOnChar("hello\tthere\tworld", '\t').length);
    Assertions.assertEquals(2, StringUtils.splitOnChar("hello\tworld", '\t').length);
    Assertions.assertEquals(1, StringUtils.splitOnChar("hello", '\t').length);

    Assertions.assertEquals("hello", StringUtils.splitOnChar("hello\tthere\tworld", '\t')[0]);
    Assertions.assertEquals("there", StringUtils.splitOnChar("hello\tthere\tworld", '\t')[1]);
    Assertions.assertEquals("world", StringUtils.splitOnChar("hello\tthere\tworld", '\t')[2]);

    Assertions.assertEquals(1, StringUtils.splitOnChar("hello\tthere\tworld\n", ' ').length);
    Assertions.assertEquals("hello\tthere\tworld\n", StringUtils.splitOnChar("hello\tthere\tworld\n", ' ')[0]);

    Assertions.assertEquals(5, StringUtils.splitOnChar("a\tb\tc\td\te", '\t').length);
    Assertions.assertEquals(5, StringUtils.splitOnChar("\t\t\t\t", '\t').length);
    Assertions.assertEquals("", StringUtils.splitOnChar("\t\t\t\t", '\t')[0]);
    Assertions.assertEquals("", StringUtils.splitOnChar("\t\t\t\t", '\t')[1]);
    Assertions.assertEquals("", StringUtils.splitOnChar("\t\t\t\t", '\t')[4]);
  }

  /*
  public void testSplitOnCharSpeed() {
    String line = "1;2;3;4;5;678;901;234567;1";
    int runs = 1000000;

    for (int gcIter = 0; gcIter < 10; ++gcIter) {
      long start = System.currentTimeMillis();
      for (int i = 0; i < runs; ++i) {
        StringUtils.split(line, ";");
      }
      System.err.println("Old: " + Redwood.formatTimeDifference(System.currentTimeMillis() - start) + " for " + runs + " splits");

      start = System.currentTimeMillis();
      for (int i = 0; i < runs; ++i) {
        StringUtils.splitOnChar(line, ';');
      }
      System.err.println("New: " + Redwood.formatTimeDifference(System.currentTimeMillis() - start) + " for " + runs + " splits");
      System.err.println();
    }
  }
  */

  @Test
  public void testStringIsNullOrEmpty() {
    Assertions.assertTrue(StringUtils.isNullOrEmpty(null));
    Assertions.assertTrue(StringUtils.isNullOrEmpty(""));
    Assertions.assertFalse(StringUtils.isNullOrEmpty(" "));
    Assertions.assertFalse(StringUtils.isNullOrEmpty("foo"));
  }

  @Test
  public void testNormalize() {
    Assertions.assertEquals("can't", StringUtils.normalize("can't"));
    Assertions.assertEquals("Beyonce", StringUtils.normalize("Beyoncé"));
    Assertions.assertEquals("krouzek", StringUtils.normalize("kroužek"));
    Assertions.assertEquals("office", StringUtils.normalize("o\uFB03ce"));
    Assertions.assertEquals("DZ", StringUtils.normalize("Ǆ"));
    Assertions.assertEquals("1⁄4", StringUtils.normalize("¼"));
    Assertions.assertEquals("한국어", StringUtils.normalize("한국어"));
    Assertions.assertEquals("조선말", StringUtils.normalize("조선말"));
    Assertions.assertEquals("が", StringUtils.normalize("が"));
    Assertions.assertEquals("か", StringUtils.normalize("か"));
  }

  private static final char[] escapeInputs = {
          '\\', '\\', '\\', '\\', '\\',
          '\\', '\\', '\\', '\\', '\\',
          '"', '"', '"',
  };

  private static final String[] csvInputs = {
          "", ",", "foo", "foo,bar", "foo,    bar",
          ",foo,bar,", "foo,\"bar\"", "\"foo,foo2\"", "1997, \"Ford\" ,E350", "foo,\"\",bar",
          "1999,Chevy,\"Venture \"\"Extended Edition, Large\"\"\",,5000.00", "\"\"\",foo,\"", "\"\"\"\",foo",
  };

  private static final String[][] csvOutputs = {
          {},
          {""},
          {"foo"},
          {"foo", "bar"},
          {"foo", "    bar"},

          {"", "foo", "bar"},
          {"foo", "bar"},
          {"foo,foo2"},
          {"1997", " Ford ", "E350"},
          {"foo", "", "bar"},

          {"1999", "Chevy", "Venture \"Extended Edition, Large\"", "", "5000.00"},
          {"\",foo,"},
          {"\"", "foo"},
  };

  @Test
  public void testCSV() {
    Assertions.assertEquals(csvInputs.length, csvOutputs.length, "Bung test");
    for (int i = 0; i < csvInputs.length; i++) {
      String[] answer = StringUtils.splitOnCharWithQuoting(csvInputs[i], ',', '"', escapeInputs[i]);
      Assertions.assertArrayEquals(csvOutputs[i], answer, "Bad CSV line handling of ex " + i + ": " + Arrays.toString(csvOutputs[i]) +
              " vs. " + Arrays.toString(answer));
    }
  }

  @Test
  public void testGetCharacterNgrams() {
    testCharacterNgram("abc", 0, 0);
    testCharacterNgram("abc", 1, 1, "a", "b", "c");
    testCharacterNgram("def", 2, 2, "de", "ef");
    testCharacterNgram("abc", 1, 2, "a", "b", "c", "ab", "bc");
    testCharacterNgram("abc", 1, 3, "a", "b", "c", "ab", "bc", "abc");
    testCharacterNgram("abc", 1, 4, "a", "b", "c", "ab", "bc", "abc");
  }

  private static void testCharacterNgram(String string, int min, int max, String... expected) {
    System.out.println(makeSet(expected));
    System.out.println(StringUtils.getCharacterNgrams(string, min, max));
    Assertions.assertEquals(makeSet(expected),
            new HashSet<>(StringUtils.getCharacterNgrams(string, min, max)));
  }

  @SafeVarargs
  private static <T> Set<T> makeSet(T... elems) {
    return new HashSet<>(Arrays.asList(elems));
  }


  @Test
  public void testExpandEnvironmentVariables() {
    Map<String, String> env = new HashMap<>();
    env.put("A", "[outA]");
    env.put("A_B", "[outA_B]");
    env.put("a_B", "[outa_B]");
    env.put("a_B45", "[outa_B45]");
    env.put("_A", "[out_A]");
    env.put("3A", "[out_3A]");

    Assertions.assertEquals("xxx [outA] xxx", StringUtils.expandEnvironmentVariables("xxx $A xxx", env));
    Assertions.assertEquals("xxx[outA] xxx", StringUtils.expandEnvironmentVariables("xxx$A xxx", env));
    Assertions.assertEquals("xxx[outA]xxx", StringUtils.expandEnvironmentVariables("xxx${A}xxx", env));
    Assertions.assertEquals("xxx [outA_B] xxx", StringUtils.expandEnvironmentVariables("xxx $A_B xxx", env));
    Assertions.assertEquals("xxx [outa_B] xxx", StringUtils.expandEnvironmentVariables("xxx $a_B xxx", env));
    Assertions.assertEquals("xxx [outa_B45] xxx", StringUtils.expandEnvironmentVariables("xxx $a_B45 xxx", env));
    Assertions.assertEquals("xxx [out_A] xxx", StringUtils.expandEnvironmentVariables("xxx $_A xxx", env));
    Assertions.assertEquals("xxx $3A xxx", StringUtils.expandEnvironmentVariables("xxx $3A xxx", env));
    Assertions.assertEquals("xxx  xxx", StringUtils.expandEnvironmentVariables("xxx $UNDEFINED xxx", env));
  }

  @Test
  public void testDecodeArray(@TempDir Path tempDir) throws IOException {
    String tempFile1 = Files.createTempFile(tempDir, "test", "tmp").toString();
    String tempFile2 = Files.createTempFile(tempDir, "test", "tmp").toString();
    String[] decodedArray = StringUtils.decodeArray('\'' + tempFile1 + "','" + tempFile2 + '\'');

    Assertions.assertEquals(2, decodedArray.length);
    Assertions.assertEquals(tempFile1, decodedArray[0]);
    Assertions.assertEquals(tempFile2, decodedArray[1]);

    String[] test10 = {"\"C:\\Users\\BELLCH~1\\AppData\\Local\\Temp\\bill-ie5804201486895318826regex_rules.txt\"",
                       "[\"C:\\Users\\BELLCH~1\\AppData\\Local\\Temp\\bill-ie5804201486895318826regex_rules.txt\"]"};
    String[] ans10 = {"C:\\Users\\BELLCH~1\\AppData\\Local\\Temp\\bill-ie5804201486895318826regex_rules.txt"};
    String[] test11 = {"C:\\Users\\BELLCH~1\\AppData\\Local\\Temp\\bill-ie5804201486895318826regex_rules.txt",
                       "[C:\\Users\\BELLCH~1\\AppData\\Local\\Temp\\bill-ie5804201486895318826regex_rules.txt]"};
    String[] ans11 = {"C:UsersBELLCH~1AppDataLocalTempbill-ie5804201486895318826regex_rules.txt"};

    for (String s : test10) {
      Assertions.assertEquals(Arrays.asList(ans10), Arrays.asList(StringUtils.decodeArray(s)));
    }
    for (String s : test11) {
      Assertions.assertEquals(Arrays.asList(ans11), Arrays.asList(StringUtils.decodeArray(s)));
    }
  }

  @Test
  public void testRegexGroups() {
    List<String> ans = Arrays.asList("42", "123", "1965");
    Assertions.assertEquals(ans, StringUtils.regexGroups(Pattern.compile("(\\d+)\\D*(\\d+)\\D*(\\d+)"), "abc-x42!123   -1965."));
  }

  @Test
  public void testEscapeJsonString() {
    Assertions.assertEquals("\\u0001\\b\\r\\u001D\\u001Fz", StringUtils.escapeJsonString("\u0001\b\r\u001d\u001fz"));
    Assertions.assertEquals("food", StringUtils.escapeJsonString("food"));
    Assertions.assertEquals("\\\\\\\"here\\u0000goes\\b\\u000B", StringUtils.escapeJsonString("\\\"here\u0000goes\b\u000B"));
  }

  private static final Pattern p = Pattern.compile("foo[dl]");
  private static final Pattern HYPHENS_DASHES = Pattern.compile("[-\u2010-\u2015]");

  @Test
  public void testIndexOfRegex() {
    Assertions.assertEquals(10, StringUtils.indexOfRegex(p, "Fred is a fool for food"));
    Assertions.assertEquals(2, StringUtils.indexOfRegex(HYPHENS_DASHES, "18-11"));
    Assertions.assertEquals(5, StringUtils.indexOfRegex(HYPHENS_DASHES, "Asian-American"));
  }

  @Test
  public void testEscapeString() {
    String str = "test'test";
    str = StringUtils.escapeString(str, new char[]{'\''},'\'');
    Assertions.assertEquals("test''test", str);
  }

  @Test
  public void testSplit() {
    Assertions.assertEquals(Arrays.asList("1", "2"), StringUtils.split("1 2"));
    Assertions.assertEquals(Arrays.asList("1"), StringUtils.split("1"));
    Assertions.assertEquals(Arrays.asList("1", "2", "3"), StringUtils.split("1 2 3"));
    Assertions.assertEquals(Arrays.asList("1", "2", "3"), StringUtils.split("1     2     3"));
    // java split semantics cut off the trailing entities for split(..., 0)
    Assertions.assertEquals(Arrays.asList("", "1", "2", "3"), StringUtils.split("   1     2     3   "));
  }

  @Test
  public void testSplitRegex() {
    Assertions.assertEquals(Arrays.asList("a", "dfa"), StringUtils.split("asdfa", "s"));
    // java split semantics cut off the trailing entities for split(..., 0)
    Assertions.assertEquals(Arrays.asList("", "sdf"), StringUtils.split("asdfa", "a"));
  }

  @Test
  public void testSplitKeepDelimiter() {
    Assertions.assertEquals(Arrays.asList("a", "s", "dfa"), StringUtils.splitKeepDelimiter("asdfa", "s"));
    // java split semantics cut off the trailing entities for split(..., 0)
    Assertions.assertEquals(Arrays.asList("asdf", "\n", "sdf"), StringUtils.splitKeepDelimiter("asdf\nsdf", "\\R"));
    Assertions.assertEquals(Arrays.asList("asdf", "\n", "\n", "sdf"), StringUtils.splitKeepDelimiter("asdf\n\nsdf", "\\R"));
    Assertions.assertEquals(Arrays.asList("\n", "asdf", "\n", "sdf"), StringUtils.splitKeepDelimiter("\nasdf\nsdf", "\\R"));
  }

  @Test
  public void testSplitLinesKeepNewlines() {
    Assertions.assertEquals(Arrays.asList("asdf", "\n", "sdf"), StringUtils.splitLinesKeepNewlines("asdf\nsdf"));
    Assertions.assertEquals(Arrays.asList("asdf", "\n", "sdf", "\n"), StringUtils.splitLinesKeepNewlines("asdf\nsdf\n"));
    Assertions.assertEquals(Arrays.asList("asdf", "\r\n", "sdf", "\n"), StringUtils.splitLinesKeepNewlines("asdf\r\nsdf\n"));
    Assertions.assertEquals(Arrays.asList("asdf", "\r\n", "sdf", "\r\n", "\r\n"), StringUtils.splitLinesKeepNewlines("asdf\r\nsdf\r\n\r\n"));
  }
}
