package edu.stanford.nlp.trees.ud;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.*;
import org.junit.Test;

public class CoNLLUDiffTest {

  private static final String[] DOG = {
    "# sent_id = dog",
    "# text = The dog barked.",
    "1\tThe\tthe\tDET\tDT\t_\t2\tdet\t_\t_",
    "2\tdog\tdog\tNOUN\tNN\t_\t3\tnsubj\t_\t_",
    "3\tbarked\tbark\tVERB\tVBD\t_\t0\troot\t_\tSpaceAfter=No",
    "4\t.\t.\tPUNCT\t.\t_\t3\tpunct\t_\t_",
  };

  private static final String[] CAT = {
    "# sent_id = cat",
    "# text = A cat sat.",
    "1\tA\ta\tDET\tDT\t_\t2\tdet\t_\t_",
    "2\tcat\tcat\tNOUN\tNN\t_\t3\tnsubj\t_\t_",
    "3\tsat\tsit\tVERB\tVBD\t_\t0\troot\t_\tSpaceAfter=No",
    "4\t.\t.\tPUNCT\t.\t_\t3\tpunct\t_\t_",
  };

  private static final String[] BIRD = {
    "# sent_id = bird",
    "# text = Birds sing.",
    "1\tBirds\tbird\tNOUN\tNNS\t_\t2\tnsubj\t_\t_",
    "2\tsing\tsing\tVERB\tVBP\t_\t0\troot\t_\tSpaceAfter=No",
    "3\t.\t.\tPUNCT\t.\t_\t2\tpunct\t_\t_",
  };

  /** Lines of a file with the given sentences, each followed by a blank line */
  private static List<String> file(String[]... sentences) {
    List<String> lines = new ArrayList<>();
    for (String[] sentence : sentences) {
      lines.addAll(Arrays.asList(sentence));
      lines.add("");
    }
    return lines;
  }

  /** A copy of a sentence with one field of one line replaced */
  private static String[] edit(String[] sentence, int line, int field, String value) {
    String[] copy = sentence.clone();
    String[] fields = copy[line].split("\t", -1);
    fields[field] = value;
    copy[line] = String.join("\t", fields);
    return copy;
  }

  private static final Pattern HUNK = Pattern.compile("^@@ -(\\d+),(\\d+) \\+(\\d+),(\\d+) @@.*");

  /**
   * Applies a unified diff to the lines of the old file, the way
   * {@code patch} would, checking that each context and removed line
   * matches the old file and that the counts in each {@code @@} line
   * are right
   */
  private static List<String> apply(List<String> oldLines, String diff) {
    List<String> result = new ArrayList<>();
    String[] lines = diff.split("\n", -1);
    assertEquals("", lines[lines.length - 1]);
    int oldIndex = 0;
    int i = 2;
    while (i < lines.length - 1) {
      Matcher m = HUNK.matcher(lines[i]);
      assertTrue("Not a hunk header: " + lines[i], m.matches());
      int oldStart = Integer.parseInt(m.group(1));
      int oldCount = Integer.parseInt(m.group(2));
      int newCount = Integer.parseInt(m.group(4));
      // a hunk with no old lines goes after the line it names, the others start on it
      int hunkStart = oldCount == 0 ? oldStart : oldStart - 1;
      assertTrue("Hunks out of order", hunkStart >= oldIndex);
      result.addAll(oldLines.subList(oldIndex, hunkStart));
      oldIndex = hunkStart;
      int seenOld = 0;
      int seenNew = 0;
      for (++i; i < lines.length - 1 && !lines[i].startsWith("@@"); ++i) {
        char prefix = lines[i].charAt(0);
        String text = lines[i].substring(1);
        if (prefix == ' ' || prefix == '-') {
          assertEquals(oldLines.get(oldIndex), text);
          ++oldIndex;
          ++seenOld;
        }
        if (prefix == ' ' || prefix == '+') {
          result.add(text);
          ++seenNew;
        }
        assertTrue("Bad line in diff: " + lines[i], prefix == ' ' || prefix == '-' || prefix == '+');
      }
      assertEquals(oldCount, seenOld);
      assertEquals(newCount, seenNew);
    }
    result.addAll(oldLines.subList(oldIndex, oldLines.size()));
    return result;
  }

  /** Diffs two files, checks that the diff turns the first into the second, and returns it */
  private static CoNLLUDiff.Result check(List<String> oldLines, List<String> newLines) {
    CoNLLUDiff.Result result = CoNLLUDiff.diff(oldLines, newLines, "old", "new");
    if (result.hasDifferences()) {
      assertTrue(result.diff.startsWith("--- old\n+++ new\n"));
      assertEquals(newLines, apply(oldLines, result.diff));
    }
    return result;
  }

  @Test
  public void testSameFiles() {
    CoNLLUDiff.Result result = check(file(DOG, CAT), file(DOG, CAT));
    assertFalse(result.hasDifferences());
    assertEquals("", result.diff);
  }

  /** Blank lines only separate sentences, so a different number of them is no difference */
  @Test
  public void testBlankLinesIgnored() {
    List<String> extra = file(DOG, CAT);
    extra.add(0, "");
    extra.add(DOG.length + 1, "   ");
    assertFalse(CoNLLUDiff.diff(file(DOG, CAT), extra, "old", "new").hasDifferences());
  }

  /** A changed relation prints the whole sentence, with the old and new line of the changed word */
  @Test
  public void testChangedRelation() {
    String[] changed = edit(DOG, 3, 7, "obj");
    CoNLLUDiff.Result result = check(file(CAT, DOG, BIRD), file(CAT, changed, BIRD));
    String expected = String.join("\n",
      "--- old",
      "+++ new",
      "@@ -8,6 +8,6 @@ dog",
      " # sent_id = dog",
      " # text = The dog barked.",
      " 1\tThe\tthe\tDET\tDT\t_\t2\tdet\t_\t_",
      "-2\tdog\tdog\tNOUN\tNN\t_\t3\tnsubj\t_\t_",
      "+2\tdog\tdog\tNOUN\tNN\t_\t3\tobj\t_\t_",
      " 3\tbarked\tbark\tVERB\tVBD\t_\t0\troot\t_\tSpaceAfter=No",
      " 4\t.\t.\tPUNCT\t.\t_\t3\tpunct\t_\t_",
      "");
    assertEquals(expected, result.diff);
    assertEquals(1, result.changedSentences);
    assertEquals(1, result.changedWords);
    assertEquals(0, result.realignedHunks);
  }

  /** Each changed word gets its old line followed by its new line */
  @Test
  public void testChangedWordsInterleaved() {
    String[] changed = edit(edit(DOG, 2, 7, "dep"), 3, 6, "1");
    CoNLLUDiff.Result result = check(file(DOG), file(changed));
    String[] lines = result.diff.split("\n");
    assertEquals("-" + DOG[2], lines[5]);
    assertEquals("+" + changed[2], lines[6]);
    assertEquals("-" + DOG[3], lines[7]);
    assertEquals("+" + changed[3], lines[8]);
    assertEquals(2, result.changedWords);
  }

  /** A changed comment is a changed sentence, but not a changed word */
  @Test
  public void testChangedComment() {
    String[] changed = DOG.clone();
    changed[1] = "# text = The dog barked!";
    CoNLLUDiff.Result result = check(file(DOG, CAT), file(changed, CAT));
    assertTrue(result.diff.contains("\n-# text = The dog barked.\n+# text = The dog barked!\n"));
    assertEquals(1, result.changedSentences);
    assertEquals(0, result.changedWords);
  }

  /** Words line up by form, so a removed word leaves the words after it as context */
  @Test
  public void testRemovedWord() {
    String[] shorter = {
      DOG[0], DOG[1], DOG[2],
      "2\tbarked\tbark\tVERB\tVBD\t_\t0\troot\t_\tSpaceAfter=No",
      "3\t.\t.\tPUNCT\t.\t_\t2\tpunct\t_\t_",
    };
    shorter[2] = "1\tThe\tthe\tDET\tDT\t_\t0\tdep\t_\t_";
    CoNLLUDiff.Result result = check(file(DOG), file(shorter));
    String[] lines = result.diff.split("\n");
    assertEquals("-" + DOG[2], lines[5]);
    assertEquals("+" + shorter[2], lines[6]);
    assertEquals("-" + DOG[3], lines[7]);
    assertEquals("-" + DOG[4], lines[8]);
    assertEquals("+" + shorter[3], lines[9]);
  }

  /** Multiword token lines are compared like any other line */
  @Test
  public void testChangedMWT() {
    String[] old = {
      "# sent_id = mwt",
      "1-2\tdon't\t_\t_\t_\t_\t_\t_\t_\t_",
      "1\tdo\tdo\tAUX\tVBP\t_\t3\taux\t_\t_",
      "2\tn't\tnot\tPART\tRB\t_\t3\tadvmod\t_\t_",
      "3\tgo\tgo\tVERB\tVB\t_\t0\troot\t_\t_",
    };
    String[] changed = edit(old, 1, 9, "Typo=Yes");
    CoNLLUDiff.Result result = check(file(old), file(changed));
    assertTrue(result.diff.contains("\n-" + old[1] + "\n+" + changed[1] + "\n " + old[2] + "\n"));
    assertEquals(1, result.changedWords);
  }

  /** One sentence split in two is labeled as a split, and the sentences around it are compared as usual */
  @Test
  public void testSplit() {
    String[] dog = {
      "# sent_id = dog-a",
      "1\tThe\tthe\tDET\tDT\t_\t2\tdet\t_\t_",
      "2\tdog\tdog\tNOUN\tNN\t_\t0\troot\t_\t_",
    };
    String[] barked = {
      "# sent_id = dog-b",
      "1\tbarked\tbark\tVERB\tVBD\t_\t0\troot\t_\tSpaceAfter=No",
      "2\t.\t.\tPUNCT\t.\t_\t1\tpunct\t_\t_",
    };
    String[] changedBird = edit(BIRD, 2, 7, "dep");
    CoNLLUDiff.Result result = check(file(CAT, DOG, BIRD), file(CAT, dog, barked, changedBird));
    assertTrue(result.diff, result.diff.contains("@@ -8,6 +8,7 @@ sentence split: dog -> dog-a, dog-b\n"));
    assertTrue(result.diff, result.diff.contains("@@ bird\n"));
    assertEquals(1, result.realignedHunks);
    assertEquals(1, result.changedSentences);
  }

  /** Two sentences joined into one are labeled as a join */
  @Test
  public void testJoin() {
    String[] joined = {
      "# sent_id = joined",
      "1\tThe\tthe\tDET\tDT\t_\t2\tdet\t_\t_",
      "2\tdog\tdog\tNOUN\tNN\t_\t3\tnsubj\t_\t_",
      "3\tbarked\tbark\tVERB\tVBD\t_\t0\troot\t_\tSpaceAfter=No",
      "4\t.\t.\tPUNCT\t.\t_\t3\tpunct\t_\t_",
      "5\tA\ta\tDET\tDT\t_\t6\tdet\t_\t_",
      "6\tcat\tcat\tNOUN\tNN\t_\t7\tnsubj\t_\t_",
      "7\tsat\tsit\tVERB\tVBD\t_\t3\tparataxis\t_\tSpaceAfter=No",
      "8\t.\t.\tPUNCT\t.\t_\t7\tpunct\t_\t_",
    };
    CoNLLUDiff.Result result = check(file(DOG, CAT, BIRD), file(joined, BIRD));
    assertTrue(result.diff, result.diff.contains("@@ -1,13 +1,9 @@ sentences joined: dog, cat -> joined\n"));
    assertEquals(1, result.realignedHunks);
    assertEquals(0, result.changedSentences);
  }

  /** Sentences with different words and different counts are labeled as changed */
  @Test
  public void testDifferentSentences() {
    CoNLLUDiff.Result result = check(file(DOG, CAT), file(BIRD));
    assertTrue(result.diff, result.diff.contains("@@ sentences changed: dog, cat -> bird\n"));
  }

  /** Sentences added or removed at the start, middle, or end of a file */
  @Test
  public void testAddedAndRemoved() {
    CoNLLUDiff.Result result = check(file(DOG, BIRD), file(CAT, DOG, BIRD));
    assertTrue(result.diff, result.diff.contains("@@ -0,0 +1,7 @@ added: cat\n"));
    check(file(DOG, BIRD), file(DOG, CAT, BIRD));
    check(file(DOG, BIRD), file(DOG, BIRD, CAT));
    result = check(file(CAT, DOG, BIRD), file(DOG, BIRD));
    assertTrue(result.diff, result.diff.contains("@@ -1,7 +0,0 @@ removed: cat\n"));
    check(file(DOG, CAT, BIRD), file(DOG, BIRD));
    check(file(DOG, BIRD, CAT), file(DOG, BIRD));
    check(file(), file(DOG));
    check(file(DOG), file());
  }

  /** A sentence with no sent_id is named by its position */
  @Test
  public void testUnnamedSentence() {
    String[] unnamed = Arrays.copyOfRange(DOG, 1, DOG.length);
    CoNLLUDiff.Result result = check(file(CAT, unnamed), file(CAT, edit(unnamed, 2, 7, "obj")));
    assertTrue(result.diff, result.diff.contains("@@ sentence 2\n"));
  }

  /** Labels list a few sentence ids and count the rest */
  @Test
  public void testLongLabel() {
    String[][] many = new String[5][];
    for (int i = 0; i < many.length; ++i) {
      many[i] = BIRD.clone();
      many[i][0] = "# sent_id = bird" + i;
    }
    CoNLLUDiff.Result result = check(file(many), file(DOG));
    assertTrue(result.diff, result.diff.contains("bird0, bird1, bird2, and 2 more -> dog\n"));
  }

  /** The length of a longest common subsequence, the slow way */
  private static int lcsLength(List<Integer> a, List<Integer> b) {
    int[][] table = new int[a.size() + 1][b.size() + 1];
    for (int i = a.size() - 1; i >= 0; --i) {
      for (int j = b.size() - 1; j >= 0; --j) {
        if (a.get(i).equals(b.get(j))) {
          table[i][j] = table[i + 1][j + 1] + 1;
        } else {
          table[i][j] = Math.max(table[i + 1][j], table[i][j + 1]);
        }
      }
    }
    return table[0][0];
  }

  /** The matches are equal items in increasing order, and as many as a longest common subsequence has */
  @Test
  public void testMatchIsLongestCommonSubsequence() {
    Random random = new Random(1234);
    for (int trial = 0; trial < 2000; ++trial) {
      List<Integer> a = new ArrayList<>();
      List<Integer> b = new ArrayList<>();
      int alphabet = 1 + random.nextInt(5);
      int aLength = random.nextInt(15);
      int bLength = random.nextInt(15);
      for (int i = 0; i < aLength; ++i) {
        a.add(random.nextInt(alphabet));
      }
      for (int i = 0; i < bLength; ++i) {
        b.add(random.nextInt(alphabet));
      }
      List<int[]> matches = CoNLLUDiff.match(a, b);
      int lastI = -1;
      int lastJ = -1;
      for (int[] match : matches) {
        assertTrue(match[0] > lastI && match[1] > lastJ);
        assertEquals(a.get(match[0]), b.get(match[1]));
        lastI = match[0];
        lastJ = match[1];
      }
      assertEquals(a + " " + b, lcsLength(a, b), matches.size());
    }
  }
}
