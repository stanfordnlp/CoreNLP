package edu.stanford.nlp.parser.lexparser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import edu.stanford.nlp.ling.TaggedWord;
import edu.stanford.nlp.parser.common.ParserUtils;
import edu.stanford.nlp.trees.Tree;
import edu.stanford.nlp.trees.Trees;

public class TreeBinarizerTest {

  private static TreeBinarizer buildBinarizer(int maxChildren) {
    TreebankLangParserParams params = new EnglishTreebankParserParams();
    return TreeBinarizer.simpleTreeBinarizer(params.headFinder(), params.treebankLanguagePack(), maxChildren);
  }

  private static List<TaggedWord> buildWords(int length) {
    List<TaggedWord> words = new ArrayList<>();
    for (int i = 0; i < length; ++i) {
      words.add(new TaggedWord("word" + i, "NN"));
    }
    return words;
  }

  private static void checkBinary(Tree tree) {
    for (Tree subtree : tree) {
      assertTrue(subtree.numChildren() <= 2, subtree.label().value());
    }
  }

  /** Nodes within the limit should be the same as if there were no limit */
  @Test
  public void testWithinLimit() {
    String[] trees = {
      "(ROOT (S (NP (DT The) (JJ quick) (JJ brown) (NN fox)) (VP (VBD jumped) (PP (IN over) (NP (DT the) (NN dog)))) (. .)))",
      "(X (NN a) (NN b) (NN c) (NN d))",
    };
    for (String text : trees) {
      Tree expected = buildBinarizer(0).transformTree(Tree.valueOf(text));
      assertEquals(expected.toString(), buildBinarizer(4).transformTree(Tree.valueOf(text)).toString());
    }
  }

  @Test
  public void testSplitEvenly() {
    Tree tree = Tree.valueOf("(ROOT (NP (NN a) (NN b) (NN c) (NN d) (NN e)))");
    assertEquals("(ROOT (NP (@NP (NN a) (NN b)) (@NP (NN c) (@NP (NN d) (NN e)))))",
                 buildBinarizer(4).transformTree(tree).toString());
  }

  /** The tree for a very long sentence which could not be parsed should not be too deep to use */
  @Test
  public void testLongSentence() {
    List<TaggedWord> words = buildWords(20000);
    Tree binarized = buildBinarizer(80).transformTree(ParserUtils.xTree(words));
    checkBinary(binarized);
    assertTrue(Trees.height(binarized) < 20);
    assertEquals(words, binarized.taggedYield());
  }
}
