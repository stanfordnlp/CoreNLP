package edu.stanford.nlp.ling.tokensregex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.ling.tokensregex.types.Value;
import edu.stanford.nlp.util.ArrayCoreMap;
import edu.stanford.nlp.util.CoreMap;

/**
 * Tests that what a rule changes is remembered for the rest of a document, and is not there for other documents.
 */
public class DocumentCursorTest {

  /** Rules where "remember" changes something, and the result of "recall" is what it is now */
  private static CoreMapExpressionExtractor<MatchedExpression> extractor(String action, String result) throws Exception {
    String rules = String.join("\n",
      "ENV.defaults[\"stage\"] = 1",
      "STATE = \"state\"",
      "MAP = { \"key\": \"old\" }",
      "LIST = ( \"old\", \"other\" )",
      "{ ruleType: \"tokens\", pattern: ( /remember/ ), action: " + action + ", result: \"ok\" }",
      "{ ruleType: \"tokens\", pattern: ( /recall/ ), result: ( " + result + " ) }");
    return CoreMapExpressionExtractor.createExtractorFromString(TokenSequencePattern.getNewEnv(), rules);
  }

  private static CoreMap sentence(String... words) {
    List<CoreLabel> tokens = new ArrayList<>();
    int offset = 0;
    for (String word : words) {
      CoreLabel token = CoreLabel.wordFromString(word);
      token.setBeginPosition(offset);
      token.setEndPosition(offset + word.length());
      tokens.add(token);
      offset += word.length() + 1;
    }
    CoreMap sentence = new ArrayCoreMap();
    sentence.set(CoreAnnotations.TextAnnotation.class, String.join(" ", words));
    sentence.set(CoreAnnotations.TokensAnnotation.class, tokens);
    return sentence;
  }

  /** The result of the last match, or null if that is the result of the rule */
  private static String last(List<MatchedExpression> matches) {
    Object result = matches.get(matches.size() - 1).getValue().get();
    // the result of a rule in parentheses is a list with one item
    Value<?> item = (Value<?>) ((List<?>) result).get(0);
    return (item != null) ? item.get().toString() : null;
  }

  private static void checkChange(String action, String result, String before, String after) throws Exception {
    CoreMapExpressionExtractor<MatchedExpression> extractor = extractor(action, result);
    assertEquals(before, last(extractor.newDocument().extractExpressions(sentence("recall"))), action);

    CoreMapExpressionExtractor<MatchedExpression>.DocumentCursor first = extractor.newDocument();
    CoreMapExpressionExtractor<MatchedExpression>.DocumentCursor second = extractor.newDocument();
    first.extractExpressions(sentence("remember"));
    assertEquals(after, last(first.extractExpressions(sentence("recall"))), action);
    // a document which is open at the same time
    assertEquals(before, last(second.extractExpressions(sentence("recall"))), action);
    // the next document
    assertEquals(before, last(extractor.newDocument().extractExpressions(sentence("recall"))), action);
    // going back to the first one
    assertEquals(after, last(first.extractExpressions(sentence("recall"))), action);

    // without a cursor, each annotation is an entire document
    assertEquals(after, last(extractor.extractExpressions(sentence("remember", "recall"))), action);
    assertEquals(before, last(extractor.extractExpressions(sentence("recall"))), action);
  }

  @Test
  public void testChanges() throws Exception {
    checkChange("Set(ENV, \"defaultStringMatchFlags\", 7)", "ENV.defaultStringMatchFlags", "0", "7");
    checkChange("Set(ENV.defaults, \"stage\", 7)", "ENV.defaults[\"stage\"]", "1", "7");
    checkChange("Set(LIST, 0, \"new\")", "LIST[0]", "old", "new");
    checkChange("Set(LIST, 0, \"new\")", "LIST.indexOf(\"new\")", "-1", "0");
  }

  /** Tags on a variable, on something inside a variable, and on a value which every pattern uses */
  @Test
  public void testTags() throws Exception {
    for (String value : new String[] { "STATE", "MAP.key", "TRUE" }) {
      checkChange("VTag(" + value + ", \"mark\", \"new\")", "GetVTag(" + value + ", \"mark\")", null, "new");
    }
  }

  /** Each thread is working on its own document, with the same extractor */
  @Test
  public void testThreads() throws Exception {
    CoreMapExpressionExtractor<MatchedExpression> extractor = extractor("Set(LIST, 0, \"new\")", "LIST[0]");
    ExecutorService threads = Executors.newFixedThreadPool(4);
    try {
      List<Future<?>> futures = new ArrayList<>();
      for (int i = 0; i < 4; ++i) {
        futures.add(threads.submit(() -> {
          for (int j = 0; j < 500; ++j) {
            CoreMapExpressionExtractor<MatchedExpression>.DocumentCursor document = extractor.newDocument();
            assertEquals("old", last(document.extractExpressions(sentence("recall"))));
            document.extractExpressions(sentence("remember"));
            assertEquals("new", last(document.extractExpressions(sentence("recall"))));
          }
        }));
      }
      for (Future<?> future : futures) {
        future.get();
      }
    } finally {
      threads.shutdownNow();
    }
  }

  /** If a field is added to Env, it needs to be copied for a document as well */
  @Test
  public void testForDocumentCopiesFields() throws Exception {
    Env env = TokenSequencePattern.getNewEnv();
    for (Field field : Env.class.getFields()) {
      if (field.getType() == int.class) {
        field.setInt(env, 7);
      } else if (field.getType() == boolean.class) {
        field.setBoolean(env, true);
      } else if (field.getType() == Class.class) {
        field.set(env, String.class);
      } else if (field.getType() == List.class) {
        field.set(env, Collections.singletonList(String.class));
      } else {
        field.set(env, new HashMap<>(Collections.singletonMap("foo", "bar")));
      }
    }
    Env document = env.forDocument();
    for (Field field : Env.class.getFields()) {
      assertEquals(field.get(env), field.get(document), field.getName());
    }

    // ENV is the environment it is in, and binding a variable is only for the document
    assertSame(env, env.get("ENV"));
    assertSame(document, document.get("ENV"));
    document.bind("foo", "bar");
    assertNull(env.get("foo"));
    assertEquals("bar", document.get("foo"));
  }

  @Test
  public void testCurrent() {
    Env env = TokenSequencePattern.getNewEnv();
    Env document = env.forDocument();
    assertSame(env, env.current());
    assertNull(env.setDocument(document));
    assertSame(document, env.current());
    assertSame(document, env.setDocument(null));
    assertSame(env, env.current());
  }
}
