package edu.stanford.nlp.ling.tokensregex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import edu.stanford.nlp.ling.CoreLabel;

/**
 * Checks that skipping the places where a pattern cannot start does not change what the pattern matches.
 *
 * @author John Bauer
 */
public class SequencePatternStartTest {

  /** Patterns which always start with one of a few elements */
  private static final String[] SKIPPABLE = {
    "a",
    "a b",
    "/a|b/ c",
    "[!{word:a}] b",
    "( a ) ( b )",
    "(?: a | b c )",
    "( a | ( b | c ) a )",
    "a? b",
    "a* b",
    "(?: a b ){0,7} c",
    "(?: a | b )+? c",
    "(?: a? b ){2,7}",
    "(?: a? ){6,7} b",
    "( a | b ) \\1",
    "a $",
    "(?: a & /a|b/ ){1,7} b",
    "(?: a b & a /b|c/ )",
  };

  /** Patterns which can match nothing, or which start some other way */
  private static final String[] NOT_SKIPPABLE = {
    "a?",
    "a*",
    "(?: a | b? )",
    "a{0,7}",
    "^ a b",
    "(?: a? & a? )",
    "a? $",
  };

  private static final String[] WORDS = {"a", "b", "c"};

  /** Every sequence of words up to this length */
  private static List<List<CoreLabel>> buildSentences(int maxLength) {
    List<List<CoreLabel>> sentences = new ArrayList<>();
    sentences.add(new ArrayList<>());
    for (int i = 0; i < sentences.size(); ++i) {
      List<CoreLabel> sentence = sentences.get(i);
      if (sentence.size() == maxLength) {
        break;
      }
      for (String word : WORDS) {
        CoreLabel token = new CoreLabel();
        token.setWord(word);
        List<CoreLabel> longer = new ArrayList<>(sentence);
        longer.add(token);
        sentences.add(longer);
      }
    }
    return sentences;
  }

  private static String describeMatches(TokenSequencePattern pattern, List<CoreLabel> sentence, boolean withResult) {
    StringBuilder description = new StringBuilder();
    TokenSequenceMatcher matcher = pattern.getMatcher(sentence);
    matcher.setMatchWithResult(withResult);
    while (matcher.find()) {
      for (int group = 0; group <= matcher.groupCount(); ++group) {
        description.append(matcher.start(group)).append('-').append(matcher.end(group)).append(' ');
      }
      if (withResult) {
        for (int i = matcher.start(); i < matcher.end(); ++i) {
          description.append(matcher.groupMatchResult(0, i - matcher.start()) != null).append(' ');
        }
      }
    }
    matcher = pattern.getMatcher(sentence);
    matcher.setMatchWithResult(withResult);
    description.append(matcher.matches());
    return description.toString();
  }

  private static void checkSameMatches(String patternString) {
    TokenSequencePattern pattern = TokenSequencePattern.compile(patternString);
    TokenSequencePattern tryEverywhere = TokenSequencePattern.compile(patternString);
    tryEverywhere.startStates = null;
    for (List<CoreLabel> sentence : buildSentences(5)) {
      for (boolean withResult : new boolean[]{false, true}) {
        assertEquals(describeMatches(tryEverywhere, sentence, withResult),
                     describeMatches(pattern, sentence, withResult),
                     () -> patternString + " on " + sentence);
      }
    }
  }

  @Test
  public void testSkippable() {
    for (String patternString : SKIPPABLE) {
      assertNotNull(TokenSequencePattern.compile(patternString).startStates, patternString);
      checkSameMatches(patternString);
    }
  }

  @Test
  public void testNotSkippable() {
    for (String patternString : NOT_SKIPPABLE) {
      assertNull(TokenSequencePattern.compile(patternString).startStates, patternString);
      checkSameMatches(patternString);
    }
  }
}
