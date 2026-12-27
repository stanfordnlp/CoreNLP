package edu.stanford.nlp.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.json.Json;
import javax.json.JsonObject;
import javax.json.JsonReader;
import javax.json.JsonValue;

import org.junit.jupiter.api.Test;

import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.ling.Word;
import edu.stanford.nlp.trees.Tree;
import edu.stanford.nlp.trees.TreeCoreAnnotations;
import edu.stanford.nlp.trees.Trees;
import edu.stanford.nlp.trees.tregex.TregexPattern;
import edu.stanford.nlp.util.CoreMap;

/**
 * Tests of the search and the response of the /tregex endpoint of {@link StanfordCoreNLPServer}.
 * These do not need a running server or any models.
 */
public class StanfordCoreNLPServerTregexTest {

  private static final String DOG = "(ROOT (S (NP (DT The) (JJ brown) (NN dog)) (VP (VBD ate) (NP (DT a) (NN fish)))))";
  private static final String HOME = "(ROOT (S (NP (PRP He)) (VP (VBD went) (ADVP (RB home)))))";

  /**
   * Build a document the way the pipeline would, with the words separated by single spaces.
   *
   * @param codepoints Whether to add codepoint offsets, as with {@code tokenize.codepoint}
   */
  private static Annotation buildDocument(boolean codepoints, String... trees) {
    StringBuilder text = new StringBuilder();
    List<CoreMap> sentences = new ArrayList<>();
    for (String treeText : trees) {
      Tree tree = Tree.valueOf(treeText);
      List<CoreLabel> tokens = new ArrayList<>();
      for (Word word : tree.yieldWords()) {
        CoreLabel token = CoreLabel.wordFromString(word.word());
        token.setOriginalText(word.word());
        token.setAfter(" ");
        token.setBeginPosition(text.length());
        if (codepoints) {
          token.set(CoreAnnotations.CodepointOffsetBeginAnnotation.class, text.codePointCount(0, text.length()));
        }
        text.append(word.word());
        token.setEndPosition(text.length());
        if (codepoints) {
          token.set(CoreAnnotations.CodepointOffsetEndAnnotation.class, text.codePointCount(0, text.length()));
        }
        text.append(" ");
        tokens.add(token);
      }
      Trees.setLeafLabels(tree, tokens);

      CoreMap sentence = new Annotation("");
      sentence.set(CoreAnnotations.TokensAnnotation.class, tokens);
      sentence.set(CoreAnnotations.SentenceIndexAnnotation.class, sentences.size());
      sentence.set(TreeCoreAnnotations.TreeAnnotation.class, tree);
      sentences.add(sentence);
    }
    Annotation document = new Annotation(text.toString());
    document.set(CoreAnnotations.SentencesAnnotation.class, sentences);
    return document;
  }

  /**
   * Build a request the way Stanza's client does when it has trees rather than text.
   * The tokens only have their words, and there are no offsets.
   */
  private static CoreNLPProtos.Document.Builder buildRequest(String... trees) {
    CoreNLPProtos.Document.Builder document = CoreNLPProtos.Document.newBuilder();
    List<String> words = new ArrayList<>();
    for (String treeText : trees) {
      Tree tree = Tree.valueOf(treeText);
      CoreNLPProtos.Sentence.Builder sentence = document.addSentenceBuilder();
      sentence.setSentenceIndex(document.getSentenceCount() - 1);
      sentence.setTokenOffsetBegin(words.size());
      for (Word word : tree.yieldWords()) {
        sentence.addTokenBuilder().setWord(word.word()).setValue(word.word()).setAfter(" ");
        words.add(word.word());
      }
      sentence.setTokenOffsetEnd(words.size());
      sentence.setParseTree(ProtobufAnnotationSerializer.toProto(tree));
    }
    document.setText(String.join(" ", words));
    return document;
  }

  /** Read a request the way the server does for {@code inputFormat=serialized} */
  private static Annotation readRequest(CoreNLPProtos.Document.Builder request) throws IOException, ClassNotFoundException {
    ByteArrayOutputStream os = new ByteArrayOutputStream();
    request.build().writeDelimitedTo(os);
    return new ProtobufAnnotationSerializer().read(new ByteArrayInputStream(os.toByteArray())).first;
  }

  /** Search the document, and return the results for each sentence */
  private static List<JsonObject> search(Annotation document, String pattern) {
    String response = StanfordCoreNLPServer.tregexToJSON(document, TregexPattern.compile(pattern));
    try (JsonReader reader = Json.createReader(new StringReader(response))) {
      return reader.readObject().getJsonArray("sentences").getValuesAs(JsonObject.class);
    }
  }

  /** The text of each match in a sentence, in order.  Also checks that the matches are numbered from 0 */
  private static List<String> spans(JsonObject sentence) {
    List<String> spans = new ArrayList<>();
    for (int i = 0; i < sentence.size(); ++i) {
      assertTrue(sentence.containsKey(Integer.toString(i)), sentence.toString());
      spans.add(sentence.getJsonObject(Integer.toString(i)).getString("spanString"));
    }
    return spans;
  }

  /** The named nodes of a match.  Each is sent as an object with the name as its only key */
  private static Map<String, JsonObject> namedNodes(JsonObject match) {
    Map<String, JsonObject> nodes = new TreeMap<>();
    for (JsonObject node : match.getJsonArray("namedNodes").getValuesAs(JsonObject.class)) {
      assertEquals(1, node.size(), node.toString());
      for (Map.Entry<String, JsonValue> entry : node.entrySet()) {
        nodes.put(entry.getKey(), entry.getValue().asJsonObject());
      }
    }
    return nodes;
  }

  private static void checkOffsets(JsonObject node, int characterBegin, int characterEnd, int codepointBegin, int codepointEnd) {
    assertEquals(characterBegin, node.getInt("characterOffsetBegin"), node.toString());
    assertEquals(characterEnd, node.getInt("characterOffsetEnd"), node.toString());
    assertEquals(codepointBegin, node.getInt("codepointOffsetBegin"), node.toString());
    assertEquals(codepointEnd, node.getInt("codepointOffsetEnd"), node.toString());
  }

  /** Clients depend on the exact layout, so check all of it once */
  @Test
  public void testLayout() {
    String expected = String.join("\n",
      "{",
      "  \"sentences\": [",
      "    {",
      "      \"0\": {",
      "        \"sentIndex\": 0,",
      "        \"characterOffsetBegin\": 14,",
      "        \"codepointOffsetBegin\": 14,",
      "        \"characterOffsetEnd\": 24,",
      "        \"codepointOffsetEnd\": 24,",
      "        \"match\": \"(VP (VBD ate)\\n  (NP (DT a) (NN fish)))\\n\",",
      "        \"spanString\": \"ate a fish\",",
      "        \"namedNodes\": [",
      "          {",
      "            \"object\": {",
      "              \"characterOffsetBegin\": 18,",
      "              \"codepointOffsetBegin\": 18,",
      "              \"characterOffsetEnd\": 24,",
      "              \"codepointOffsetEnd\": 24,",
      "              \"match\": \"(NP (DT a) (NN fish))\\n\",",
      "              \"spanString\": \"a fish\"",
      "            }",
      "          }",
      "        ]",
      "      }",
      "    },",
      "    {",
      "    }",
      "  ]",
      "}");
    String response = StanfordCoreNLPServer.tregexToJSON(buildDocument(true, DOG, HOME), TregexPattern.compile("VP < NP=object"));
    assertEquals(expected, response);
  }

  /** There should be a result for every sentence, even if it is empty, and each match should know its sentence */
  @Test
  public void testMultipleSentences() {
    List<JsonObject> sentences = search(buildDocument(false, DOG, HOME, DOG), "NP < NN");
    assertEquals(3, sentences.size());
    assertEquals(Arrays.asList("The brown dog", "a fish"), spans(sentences.get(0)));
    assertEquals(Collections.emptyList(), spans(sentences.get(1)));
    assertEquals(Arrays.asList("The brown dog", "a fish"), spans(sentences.get(2)));
    for (JsonValue match : sentences.get(2).values()) {
      assertEquals(2, match.asJsonObject().getInt("sentIndex"));
      assertEquals(0, match.asJsonObject().getJsonArray("namedNodes").size());
    }
  }

  @Test
  public void testNamedNodes() {
    JsonObject match = search(buildDocument(false, DOG), "VP=v < NP=o $ NP=s").get(0).getJsonObject("0");
    Map<String, JsonObject> nodes = namedNodes(match);
    assertEquals("[o, s, v]", nodes.keySet().toString());
    assertEquals("a fish", nodes.get("o").getString("spanString"));
    assertEquals("The brown dog", nodes.get("s").getString("spanString"));
    assertEquals("(NP (DT The) (JJ brown) (NN dog))\n", nodes.get("s").getString("match"));
    // offsets are those of the named node, not of the entire match
    assertEquals(0, nodes.get("s").getInt("characterOffsetBegin"));
    assertEquals(13, nodes.get("s").getInt("characterOffsetEnd"));
    assertEquals("ate a fish", nodes.get("v").getString("spanString"));
  }

  /** Names which are not part of a particular match should be left out of it */
  @Test
  public void testUnusedNames() {
    JsonObject optional = search(buildDocument(false, DOG), "NP ?< JJ=adj").get(0);
    assertEquals(Arrays.asList("The brown dog", "a fish"), spans(optional));
    assertEquals("brown", namedNodes(optional.getJsonObject("0")).get("adj").getString("spanString"));
    assertEquals(Collections.emptySet(), namedNodes(optional.getJsonObject("1")).keySet());

    List<JsonObject> disjunction = search(buildDocument(false, DOG, HOME), "NP [ < JJ=adj | < PRP=pron ]");
    assertEquals(Collections.singleton("adj"), namedNodes(disjunction.get(0).getJsonObject("0")).keySet());
    assertEquals(Collections.singleton("pron"), namedNodes(disjunction.get(1).getJsonObject("0")).keySet());
  }

  /** An emoji is one codepoint but two Java chars, so the two types of offsets are different after one */
  @Test
  public void testOffsets() {
    // fox in Chinese, then as an emoji
    String fox = "(ROOT (S (NP (NN \uD83E\uDD8A) (NN \u72d0\u72f8)) (VP (VBD ate))))";
    JsonObject match = search(buildDocument(true, fox), "NP $ VP=vp").get(0).getJsonObject("0");
    assertEquals("\uD83E\uDD8A \u72d0\u72f8", match.getString("spanString"));
    checkOffsets(match, 0, 5, 0, 4);
    checkOffsets(namedNodes(match).get("vp"), 6, 9, 5, 8);

    match = search(buildDocument(false, fox), "VP").get(0).getJsonObject("0");
    assertEquals(6, match.getInt("characterOffsetBegin"));
    assertEquals(9, match.getInt("characterOffsetEnd"));
    assertFalse(match.containsKey("codepointOffsetBegin"));
    assertFalse(match.containsKey("codepointOffsetEnd"));
  }

  /** Text which has a special meaning in JSON should arrive unchanged */
  @Test
  public void testEscaping() {
    JsonObject match = search(buildDocument(false, "(ROOT (NP (`` \") (NN a\\b) ('' \")))"), "NP").get(0).getJsonObject("0");
    assertEquals("\" a\\b \"", match.getString("spanString"));
    assertEquals("(NP (`` \") (NN a\\b) ('' \"))\n", match.getString("match"));
  }

  /** Trees sent by a client should work without having to parse the text */
  @Test
  public void testSerializedTrees() throws IOException, ClassNotFoundException {
    Annotation document = readRequest(buildRequest(DOG, HOME, "(ROOT (NP (NN \u72d0\u72f8)))"));
    List<JsonObject> sentences = search(document, "NP=np < /^(NN|PRP)$/=head");
    assertEquals(3, sentences.size());
    assertEquals(Arrays.asList("The brown dog", "a fish"), spans(sentences.get(0)));
    assertEquals(Arrays.asList("He"), spans(sentences.get(1)));
    assertEquals(Arrays.asList("\u72d0\u72f8"), spans(sentences.get(2)));

    JsonObject match = sentences.get(1).getJsonObject("0");
    assertEquals(1, match.getInt("sentIndex"));
    assertEquals("(NP (PRP He))\n", match.getString("match"));
    assertEquals("(PRP He)\n", namedNodes(match).get("head").getString("match"));
    // the client did not send any offsets, so there should not be any in the response
    assertFalse(match.containsKey("characterOffsetBegin"), match.toString());
    assertFalse(match.containsKey("characterOffsetEnd"), match.toString());
  }

  /** The sentence index is optional in the protobuf.  Without it, use the position of the sentence */
  @Test
  public void testSerializedWithoutSentenceIndex() throws IOException, ClassNotFoundException {
    CoreNLPProtos.Document.Builder request = buildRequest(DOG, HOME);
    request.getSentenceBuilder(0).clearSentenceIndex();
    request.getSentenceBuilder(1).clearSentenceIndex();
    List<JsonObject> sentences = search(readRequest(request), "NP");
    assertEquals(0, sentences.get(0).getJsonObject("1").getInt("sentIndex"));
    assertEquals(1, sentences.get(1).getJsonObject("0").getInt("sentIndex"));
  }

  /** If the client does send offsets with its trees, they should be in the response */
  @Test
  public void testSerializedOffsets() throws IOException, ClassNotFoundException {
    CoreNLPProtos.Document.Builder request = buildRequest("(ROOT (NP (DT the) (NN dog)))");
    CoreNLPProtos.Sentence.Builder sentence = request.getSentenceBuilder(0);
    sentence.getTokenBuilder(0).setBeginChar(10).setEndChar(13).setCodepointOffsetBegin(8).setCodepointOffsetEnd(11);
    sentence.getTokenBuilder(1).setBeginChar(14).setEndChar(17).setCodepointOffsetBegin(12).setCodepointOffsetEnd(15);
    JsonObject match = search(readRequest(request), "NP < NN=noun").get(0).getJsonObject("0");
    checkOffsets(match, 10, 17, 8, 15);
    checkOffsets(namedNodes(match).get("noun"), 14, 17, 12, 15);
  }

  /** The most likely cause is forgetting the parse annotator, so the error should mention it */
  @Test
  public void testMissingTree() {
    Annotation document = buildDocument(false, DOG, HOME);
    document.get(CoreAnnotations.SentencesAnnotation.class).get(1).remove(TreeCoreAnnotations.TreeAnnotation.class);
    IllegalStateException e = assertThrows(IllegalStateException.class, () -> search(document, "NP"));
    assertTrue(e.getMessage().contains("parse annotator"), e.getMessage());
  }
}
