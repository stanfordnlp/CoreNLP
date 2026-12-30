package edu.stanford.nlp.trees.ud;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Compares two CoNLL-U files sentence by sentence and prints the
 * sentences which differ, each one whole.
 *<br>
 * Sentences are first matched by their words, so a sentence which is
 * split in two, two sentences joined into one, or a sentence added
 * or removed only affects the sentences involved, and every other
 * sentence is still compared with its counterpart.  Two matched
 * sentences which differ in any line, such as the head or relation
 * of one word, are printed in full: an unchanged line is prefixed
 * with a space, and a changed word is shown as its old line prefixed
 * with {@code -} followed by its new line prefixed with {@code +}.
 * Inside a sentence, words are matched by their forms, so a word
 * added to or removed from a sentence does not change how the rest
 * of its words line up.
 *<br>
 * The output is a unified diff whose hunks are whole sentences, so
 * editors which color diffs color it, and {@code patch} applies it to
 * the first file to produce the second.  The {@code @@} line of each
 * hunk names the sentence by its {@code sent_id}, and says when a
 * hunk splits, joins, adds, or removes sentences.
 *<br>
 * The files are compared as text, not read into graphs, so every
 * difference shows up, including the order of the keys in the Misc
 * column and the lines of multiword tokens and empty nodes.  Blank
 * lines only separate sentences; how many there are is not compared.
 *<br>
 * Usage:
 *<pre>
 * java edu.stanford.nlp.trees.ud.CoNLLUDiff old.conllu new.conllu
 *</pre>
 * The diff goes to stdout and a count of the changes to stderr.  The
 * exit status is 0 if the files have the same sentences, 1 if they
 * differ, and 2 for a usage error, the same as {@code diff}.
 *
 * @author John Bauer
 */
public class CoNLLUDiff {

  /** One sentence of a file: a run of lines with no blank line in it */
  static class Sentence {
    /** Index of the sentence's first line in its file, counting from 0 */
    final int start;
    /** The sentence's lines, comments first, then words */
    final List<String> lines;
    /**
     * Where the next sentence starts, or the length of the file for
     * the last sentence, so that the lines from {@code start} to
     * {@code next} are the sentence and the blank lines after it
     */
    int next;
    /** The sentence's position in its file, counting from 1 */
    final int number;

    Sentence(int start, List<String> lines, int number) {
      this.start = start;
      this.lines = lines;
      this.number = number;
    }

    /** The index of the line after the sentence's last line */
    int end() {
      return start + lines.size();
    }

    /** The number of comment lines at the start of the sentence */
    int commentCount() {
      int count = 0;
      while (count < lines.size() && lines.get(count).startsWith("#")) {
        ++count;
      }
      return count;
    }

    /**
     * The forms of the sentence's words, separated by spaces.
     * Multiword token lines and empty nodes are left out, so this is
     * the same whether or not the words are grouped into tokens.
     */
    String words() {
      StringBuilder words = new StringBuilder();
      for (String line : lines) {
        String[] fields = line.split("\t", 3);
        if (fields.length < 2 || !isWordId(fields[0])) {
          continue;
        }
        if (words.length() > 0) {
          words.append(' ');
        }
        words.append(fields[1]);
      }
      return words.toString();
    }

    /** The {@code sent_id} of the sentence, or its position in the file if it has none */
    String id() {
      for (String line : lines) {
        if (!line.startsWith("#")) {
          break;
        }
        String comment = line.substring(1).trim();
        if (comment.startsWith("sent_id") && comment.indexOf('=') >= 0) {
          return comment.substring(comment.indexOf('=') + 1).trim();
        }
      }
      return "sentence " + number;
    }
  }

  /** The diff of two files, and how much of them changed */
  public static class Result {
    /** The unified diff, or the empty string if the files have the same sentences */
    public final String diff;
    /** Sentences which were matched and differ */
    public final int changedSentences;
    /** Words which differ in the matched sentences, counting each changed, added, or removed line once */
    public final int changedWords;
    /** Hunks which split, join, add, or remove sentences */
    public final int realignedHunks;

    Result(String diff, int changedSentences, int changedWords, int realignedHunks) {
      this.diff = diff;
      this.changedSentences = changedSentences;
      this.changedWords = changedWords;
      this.realignedHunks = realignedHunks;
    }

    /** Whether the files differ at all */
    public boolean hasDifferences() {
      return !diff.isEmpty();
    }

    @Override
    public String toString() {
      return changedSentences + " sentence(s) changed, " + changedWords + " word(s) changed, " +
        realignedHunks + " hunk(s) splitting, joining, adding, or removing sentences";
    }
  }

  private final List<String> oldLines;
  private final List<String> newLines;
  private final StringBuilder out = new StringBuilder();
  private int changedSentences = 0;
  private int changedWords = 0;
  private int realignedHunks = 0;

  private CoNLLUDiff(List<String> oldLines, List<String> newLines) {
    this.oldLines = oldLines;
    this.newLines = newLines;
  }

  /** Whether the first field of a line is the id of a word, as opposed to a multiword token range or an empty node */
  static boolean isWordId(String id) {
    if (id.isEmpty()) {
      return false;
    }
    for (int i = 0; i < id.length(); ++i) {
      if (!Character.isDigit(id.charAt(i))) {
        return false;
      }
    }
    return true;
  }

  /**
   * Splits the lines of a file into sentences.  A sentence is a run
   * of lines with no blank line in it.  A line with only whitespace
   * counts as blank.
   */
  static List<Sentence> readSentences(List<String> lines) {
    List<Sentence> sentences = new ArrayList<>();
    int i = 0;
    while (i < lines.size()) {
      if (lines.get(i).trim().isEmpty()) {
        ++i;
        continue;
      }
      int start = i;
      while (i < lines.size() && !lines.get(i).trim().isEmpty()) {
        ++i;
      }
      if (!sentences.isEmpty()) {
        sentences.get(sentences.size() - 1).next = start;
      }
      sentences.add(new Sentence(start, new ArrayList<>(lines.subList(start, i)), sentences.size() + 1));
    }
    if (!sentences.isEmpty()) {
      sentences.get(sentences.size() - 1).next = lines.size();
    }
    return sentences;
  }

  /**
   * Finds a longest common subsequence of two lists, comparing items
   * with {@code equals}.  Common items at the start and end are
   * matched directly, and the rest with the greedy algorithm of Myers
   * (1986), which takes time and memory in proportion to the square
   * of the number of differences, so it is fast for lists which are
   * mostly the same.
   *
   * @return the matched pairs, each the index of an item in {@code a}
   *   and the index of the equal item in {@code b}, in order
   */
  static <T> List<int[]> match(List<T> a, List<T> b) {
    int n = a.size();
    int m = b.size();
    int prefix = 0;
    while (prefix < n && prefix < m && a.get(prefix).equals(b.get(prefix))) {
      ++prefix;
    }
    int suffix = 0;
    while (suffix < n - prefix && suffix < m - prefix && a.get(n - 1 - suffix).equals(b.get(m - 1 - suffix))) {
      ++suffix;
    }

    List<int[]> matches = new ArrayList<>();
    for (int i = 0; i < prefix; ++i) {
      matches.add(new int[] { i, i });
    }
    matches.addAll(myers(a.subList(prefix, n - suffix), b.subList(prefix, m - suffix), prefix, prefix));
    for (int i = suffix; i > 0; --i) {
      matches.add(new int[] { n - i, m - i });
    }
    return matches;
  }

  /**
   * Myers' greedy algorithm for the shortest edit script, keeping
   * the frontier of each round so the path can be traced back.
   *
   * @param aOffset added to each index in {@code a} in the result
   * @param bOffset added to each index in {@code b} in the result
   */
  private static <T> List<int[]> myers(List<T> a, List<T> b, int aOffset, int bOffset) {
    int n = a.size();
    int m = b.size();
    if (n == 0 || m == 0) {
      return new ArrayList<>();
    }
    int max = n + m;
    // v[offset + k] is the furthest x reached on diagonal k = x - y
    int offset = max + 1;
    int[] v = new int[2 * max + 3];
    // trace.get(d) holds v for diagonals -d-1 .. d+1 as it was before round d
    List<int[]> trace = new ArrayList<>();
    int rounds = -1;
    for (int d = 0; d <= max && rounds < 0; ++d) {
      trace.add(Arrays.copyOfRange(v, offset - d - 1, offset + d + 2));
      for (int k = -d; k <= d; k += 2) {
        int x;
        if (k == -d || (k != d && v[offset + k - 1] < v[offset + k + 1])) {
          x = v[offset + k + 1];
        } else {
          x = v[offset + k - 1] + 1;
        }
        int y = x - k;
        while (x < n && y < m && a.get(x).equals(b.get(y))) {
          ++x;
          ++y;
        }
        v[offset + k] = x;
        if (x >= n && y >= m) {
          rounds = d;
          break;
        }
      }
    }

    List<int[]> reversed = new ArrayList<>();
    int x = n;
    int y = m;
    for (int d = rounds; d > 0; --d) {
      int[] before = trace.get(d);
      int k = x - y;
      int previousK;
      if (k == -d || (k != d && before[k - 1 + d + 1] < before[k + 1 + d + 1])) {
        previousK = k + 1;
      } else {
        previousK = k - 1;
      }
      int previousX = before[previousK + d + 1];
      int previousY = previousX - previousK;
      while (x > previousX && y > previousY) {
        --x;
        --y;
        reversed.add(new int[] { x + aOffset, y + bOffset });
      }
      x = previousX;
      y = previousY;
    }
    while (x > 0 && y > 0) {
      --x;
      --y;
      reversed.add(new int[] { x + aOffset, y + bOffset });
    }

    List<int[]> matches = new ArrayList<>(reversed.size());
    for (int i = reversed.size() - 1; i >= 0; --i) {
      matches.add(reversed.get(i));
    }
    return matches;
  }

  /**
   * The key a line is matched by inside a sentence: the form for a
   * word, multiword token, or empty node, so a word whose annotation
   * changed still lines up with its old self, and the whole line for
   * a comment or anything else.
   */
  private static String lineKey(String line) {
    if (line.startsWith("#")) {
      return line;
    }
    String[] fields = line.split("\t", 3);
    if (fields.length < 2) {
      return line;
    }
    String id = fields[0];
    String kind = isWordId(id) ? "word" : (id.indexOf('-') >= 0 ? "mwt" : "empty");
    return kind + "\t" + fields[1];
  }

  /** Writes the {@code @@} line of a hunk.  Starts count from 0, as in the line lists. */
  private void hunkHeader(int oldStart, int oldCount, int newStart, int newCount, String label) {
    // a hunk with no lines on one side names the line before it, so it is not shifted by one
    out.append("@@ -").append(oldCount == 0 ? oldStart : oldStart + 1).append(',').append(oldCount);
    out.append(" +").append(newCount == 0 ? newStart : newStart + 1).append(',').append(newCount);
    out.append(" @@ ").append(label).append('\n');
  }

  private void line(char prefix, String line) {
    out.append(prefix).append(line).append('\n');
  }

  /**
   * Writes two runs of lines matched by key: equal lines as context,
   * a matched pair which differs as the old line followed by the new
   * one, and the unmatched lines between matches as removed and
   * added.  If the same number of lines is unmatched on both sides,
   * they are paired up in order, so a changed word reads the same
   * way whether or not its form changed.
   *
   * @param countWords whether the changed lines count as changed words
   */
  private void alignLines(List<String> oldRun, List<String> newRun, boolean countWords) {
    List<String> oldKeys = new ArrayList<>();
    for (String line : oldRun) {
      oldKeys.add(lineKey(line));
    }
    List<String> newKeys = new ArrayList<>();
    for (String line : newRun) {
      newKeys.add(lineKey(line));
    }
    List<int[]> matches = match(oldKeys, newKeys);
    matches.add(new int[] { oldRun.size(), newRun.size() });

    int i = 0;
    int j = 0;
    for (int[] match : matches) {
      int oldGap = match[0] - i;
      int newGap = match[1] - j;
      if (oldGap == newGap) {
        for (int g = 0; g < oldGap; ++g) {
          line('-', oldRun.get(i + g));
          line('+', newRun.get(j + g));
        }
        if (countWords) {
          changedWords += oldGap;
        }
      } else {
        for (int g = 0; g < oldGap; ++g) {
          line('-', oldRun.get(i + g));
        }
        for (int g = 0; g < newGap; ++g) {
          line('+', newRun.get(j + g));
        }
        if (countWords) {
          changedWords += Math.max(oldGap, newGap);
        }
      }
      i = match[0];
      j = match[1];
      if (i < oldRun.size()) {
        String oldLine = oldRun.get(i);
        String newLine = newRun.get(j);
        if (oldLine.equals(newLine)) {
          line(' ', oldLine);
        } else {
          line('-', oldLine);
          line('+', newLine);
          if (countWords) {
            ++changedWords;
          }
        }
        ++i;
        ++j;
      }
    }
  }

  /** Writes a hunk for two matched sentences, if they differ */
  private void comparePair(Sentence oldSentence, Sentence newSentence) {
    if (oldSentence.lines.equals(newSentence.lines)) {
      return;
    }
    ++changedSentences;
    hunkHeader(oldSentence.start, oldSentence.lines.size(), newSentence.start, newSentence.lines.size(), newSentence.id());
    int oldComments = oldSentence.commentCount();
    int newComments = newSentence.commentCount();
    alignLines(oldSentence.lines.subList(0, oldComments), newSentence.lines.subList(0, newComments), false);
    alignLines(oldSentence.lines.subList(oldComments, oldSentence.lines.size()),
               newSentence.lines.subList(newComments, newSentence.lines.size()), true);
  }

  /** The most sentence ids a hunk's label lists before it gives a count of the rest */
  static final int MAX_LABEL_IDS = 3;

  /** The ids of some sentences, for a hunk's label, with a count in place of all but the first few */
  private static String ids(List<Sentence> sentences) {
    StringBuilder ids = new StringBuilder();
    for (int i = 0; i < sentences.size() && i < MAX_LABEL_IDS; ++i) {
      if (ids.length() > 0) {
        ids.append(", ");
      }
      ids.append(sentences.get(i).id());
    }
    if (sentences.size() > MAX_LABEL_IDS) {
      ids.append(", and ").append(sentences.size() - MAX_LABEL_IDS).append(" more");
    }
    return ids.toString();
  }

  private static String joinedWords(List<Sentence> sentences) {
    StringBuilder words = new StringBuilder();
    for (Sentence sentence : sentences) {
      if (words.length() > 0) {
        words.append(' ');
      }
      words.append(sentence.words());
    }
    return words.toString();
  }

  /**
   * Writes the sentences between two matches.  The same number on
   * each side are compared in order.  Otherwise they go in one hunk,
   * old sentences removed and new sentences added, labeled a split or
   * a join if the words are the same and only the sentence breaks
   * moved.
   *
   * @param nextOld where the old file continues after the run, for placing added sentences
   * @param nextNew where the new file continues after the run, for placing removed sentences
   */
  private void compareRun(List<Sentence> oldRun, List<Sentence> newRun, int nextOld, int nextNew) {
    if (oldRun.size() == newRun.size()) {
      for (int i = 0; i < oldRun.size(); ++i) {
        comparePair(oldRun.get(i), newRun.get(i));
      }
      return;
    }
    ++realignedHunks;

    String label;
    if (oldRun.isEmpty()) {
      label = "added: " + ids(newRun);
    } else if (newRun.isEmpty()) {
      label = "removed: " + ids(oldRun);
    } else {
      String kind;
      if (!joinedWords(oldRun).equals(joinedWords(newRun))) {
        kind = "sentences changed";
      } else if (oldRun.size() < newRun.size()) {
        kind = "sentence split";
      } else {
        kind = "sentences joined";
      }
      label = kind + ": " + ids(oldRun) + " -> " + ids(newRun);
    }

    // With sentences on both sides, the hunk runs from the first
    // sentence's first line to the last sentence's last line.  With
    // sentences on one side only, it takes the blank lines after each
    // one as well, so that the sentences around it are still separated.
    int oldStart;
    int oldEnd;
    int newStart;
    int newEnd;
    if (oldRun.isEmpty()) {
      oldStart = nextOld;
      oldEnd = nextOld;
      newStart = newRun.get(0).start;
      newEnd = newRun.get(newRun.size() - 1).next;
    } else if (newRun.isEmpty()) {
      oldStart = oldRun.get(0).start;
      oldEnd = oldRun.get(oldRun.size() - 1).next;
      newStart = nextNew;
      newEnd = nextNew;
    } else {
      oldStart = oldRun.get(0).start;
      oldEnd = oldRun.get(oldRun.size() - 1).end();
      newStart = newRun.get(0).start;
      newEnd = newRun.get(newRun.size() - 1).end();
    }
    hunkHeader(oldStart, oldEnd - oldStart, newStart, newEnd - newStart, label);
    for (int i = oldStart; i < oldEnd; ++i) {
      line('-', oldLines.get(i));
    }
    for (int i = newStart; i < newEnd; ++i) {
      line('+', newLines.get(i));
    }
  }

  private Result run(String oldName, String newName) {
    List<Sentence> oldSentences = readSentences(oldLines);
    List<Sentence> newSentences = readSentences(newLines);
    List<String> oldWords = new ArrayList<>();
    for (Sentence sentence : oldSentences) {
      oldWords.add(sentence.words());
    }
    List<String> newWords = new ArrayList<>();
    for (Sentence sentence : newSentences) {
      newWords.add(sentence.words());
    }

    List<int[]> matches = match(oldWords, newWords);
    matches.add(new int[] { oldSentences.size(), newSentences.size() });
    int i = 0;
    int j = 0;
    for (int[] match : matches) {
      int nextOld = match[0] < oldSentences.size() ? oldSentences.get(match[0]).start : oldLines.size();
      int nextNew = match[1] < newSentences.size() ? newSentences.get(match[1]).start : newLines.size();
      compareRun(oldSentences.subList(i, match[0]), newSentences.subList(j, match[1]), nextOld, nextNew);
      if (match[0] < oldSentences.size()) {
        comparePair(oldSentences.get(match[0]), newSentences.get(match[1]));
      }
      i = match[0] + 1;
      j = match[1] + 1;
    }

    String diff = "";
    if (out.length() > 0) {
      diff = "--- " + oldName + "\n+++ " + newName + "\n" + out;
    }
    return new Result(diff, changedSentences, changedWords, realignedHunks);
  }

  /**
   * Compares the lines of two CoNLL-U files.
   *
   * @param oldLines the lines of the first file, without line endings
   * @param newLines the lines of the second file, without line endings
   * @param oldName the name of the first file, for the diff's header
   * @param newName the name of the second file, for the diff's header
   */
  public static Result diff(List<String> oldLines, List<String> newLines, String oldName, String newName) {
    return new CoNLLUDiff(oldLines, newLines).run(oldName, newName);
  }

  /** Reads a file as UTF-8 lines, dropping a carriage return at the end of each line */
  static List<String> readLines(String path) throws IOException {
    List<String> lines = new ArrayList<>();
    for (String line : Files.readAllLines(Paths.get(path), StandardCharsets.UTF_8)) {
      if (line.endsWith("\r")) {
        line = line.substring(0, line.length() - 1);
      }
      lines.add(line);
    }
    return lines;
  }

  /**
   * Compares the two files named on the command line.
   *
   * @param args the old file and the new file
   * @throws IOException if a file cannot be read
   */
  public static void main(String[] args) throws IOException {
    if (args.length != 2) {
      System.err.println("Usage: java " + CoNLLUDiff.class.getName() + " old.conllu new.conllu");
      System.exit(2);
    }
    Result result = diff(readLines(args[0]), readLines(args[1]), args[0], args[1]);
    PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8.name());
    out.print(result.diff);
    out.flush();
    System.err.println(result);
    System.exit(result.hasDifferences() ? 1 : 0);
  }
}
