package edu.stanford.nlp.semgraph.semgrex.ssurgeon;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.ling.IndexedWord;
import edu.stanford.nlp.semgraph.SemanticGraph;
import edu.stanford.nlp.semgraph.semgrex.SemgrexGraphs;
import edu.stanford.nlp.semgraph.semgrex.SemgrexMatch;
import edu.stanford.nlp.util.StringUtils;


/**
 * Combines two or more words into one MWT
 *<br>
 * For the most part, the nodes themselves are unchanged, but the
 * nodes now have the CoreAnnotations representing MWTness added
 *<br>
 * This is a convenience operation which exists because the basic
 * version of it using EditNode is a bit of a pain
 *
 * @author John Bauer
 */
public class CombineMWT extends SsurgeonEdit {
  /** The name of this operation in an Ssurgeon edit string */
  public static final String LABEL = "combineMWT";
  final List<String> names;
  final String word;

  /**
   * Creates a CombineMWT for the given nodes.
   *
   * @param names the names of the nodes to combine; the list is copied
   * @param word the text of the MWT, or null or empty to concatenate the words
   * @throws SsurgeonParseException if there are fewer than two names
   */
  public CombineMWT(List<String> names, String word) {
    this.names = new ArrayList<>(names);
    this.word = word;
    if (names.size() < 2) {
      throw new SsurgeonParseException("Cannot combine MWT out of only " + names.size() + " words");
    }
  }

  /**
   * Emits a parseable instruction string.
   */
  @Override
  public String toEditString() {
    StringWriter buf = new StringWriter();
    buf.write(LABEL);
    for (String name : names) {
      buf.write("\t");
      buf.write(Ssurgeon.NODENAME_ARG);
      buf.write(" ");
      buf.write(name);
    }
    if (word != null && !word.equals("")) {
      buf.write("\t");
      buf.write("-word ");
      buf.write(word);
    }
    return buf.toString();
  }

  /**
   * Combine the nodes named in the expression, as long as they are all in a row
   *<br>
   * When the MWT text is the concatenation of the words, and the nodes
   * overlap an MWT which is already there, the new MWT covers both.
   * For example, with {@code {}=first . {word:/n't|'ve/}=second}, the
   * words "could n't 've" become the one MWT "couldn't've".  Without
   * that, "couldn't" and "n't've" would each take over the word "n't"
   * from the other, and a pattern run with
   * {@link SsurgeonPattern#iterate} would never stop.  An MWT with text
   * given by {@code -word} covers only the named nodes.
   *<br>
   * The words of a token are the words of the basic graph.  The graphs
   * share their words, so the MWT is seen in all of them.  An empty or
   * copy word, such as one found only in the enhanced graph, is part of
   * no token, so a match which names one is left alone.
   */
  @Override
  public boolean evaluate(SemgrexGraphs graphs, SemgrexMatch sm) {
    List<IndexedWord> nodes = new ArrayList<>();
    for (String name : names) {
      IndexedWord node = sm.getNode(name);
      if (node == null || node.getEmptyIndex() != 0 || node.copyCount() != 0) {
        return false;
      }
      nodes.add(node);
    }
    Collections.sort(nodes);
    for (int i = 0; i < nodes.size() - 1; ++i) {
      // if the nodes aren't consecutive, then punt
      if (nodes.get(i).index() != nodes.get(i+1).index() - 1) {
        return false;
      }
    }

    int startIndex = nodes.get(0).index();
    int endIndex = nodes.get(nodes.size() - 1).index();

    String newWord = this.word;
    if (newWord == null || newWord.equals("")) {
      SemanticGraph sg = graphs.getDefault();
      // take in the rest of any MWT which the first or last node is part of
      while (isLaterWordOfMWT(sg.getNodeByIndexSafe(startIndex)) &&
             sg.getNodeByIndexSafe(startIndex - 1) != null) {
        --startIndex;
      }
      while (isLaterWordOfMWT(sg.getNodeByIndexSafe(endIndex + 1))) {
        ++endIndex;
      }
      StringBuilder newWordBuilder = new StringBuilder();
      for (int index = startIndex; index <= endIndex; ++index) {
        newWordBuilder.append(sg.getNodeByIndex(index).word());
      }
      newWord = newWordBuilder.toString();
    }

    boolean changed = false;
    for (IndexedWord vertex : graphs.getDefault().vertexSet()) {
      if (vertex.index() >= startIndex && vertex.index() <= endIndex) {
        if (!vertex.containsKey(CoreAnnotations.IsMultiWordTokenAnnotation.class) ||
            !vertex.get(CoreAnnotations.IsMultiWordTokenAnnotation.class)) {
          changed = true;
          vertex.set(CoreAnnotations.IsMultiWordTokenAnnotation.class, true);
        }
        if (!vertex.containsKey(CoreAnnotations.MWTTokenTextAnnotation.class) ||
            !vertex.get(CoreAnnotations.MWTTokenTextAnnotation.class).equals(newWord)) {
          changed = true;
          vertex.set(CoreAnnotations.MWTTokenTextAnnotation.class, newWord);
        }
        if (vertex.index() == startIndex) {
          if (!vertex.containsKey(CoreAnnotations.IsFirstWordOfMWTAnnotation.class) ||
              !vertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class)) {
            changed = true;
            vertex.set(CoreAnnotations.IsFirstWordOfMWTAnnotation.class, true);
          }
        } else if (!vertex.containsKey(CoreAnnotations.IsFirstWordOfMWTAnnotation.class) ||
                   vertex.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class)) {
          changed = true;
          vertex.set(CoreAnnotations.IsFirstWordOfMWTAnnotation.class, false);
        }
      }
    }

    return changed;
  }

  /**
   * Whether the word is part of an MWT, but not its first word.
   */
  private static boolean isLaterWordOfMWT(IndexedWord word) {
    return (word != null &&
            Boolean.TRUE.equals(word.get(CoreAnnotations.IsMultiWordTokenAnnotation.class)) &&
            Boolean.FALSE.equals(word.get(CoreAnnotations.IsFirstWordOfMWTAnnotation.class)));
  }
}
