package edu.stanford.nlp.pipeline;

import java.util.*;

import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.ling.SentenceUtils;
import edu.stanford.nlp.util.CoreMap;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import edu.stanford.nlp.util.PropertiesUtils;


/** Tests for converting token sequences to sentences. Also effectively includes some CleanXML tests.
 *
 *  @author Adam Vogel
 *  @author Christopher Manning
 */
public class WordsToSentencesAnnotatorTest {

  @Test
  public void testAnnotator() {
    String text = "I saw Dr. Spock yesterday, he was speaking with Mr. McCoy.  They were walking down Mullholand Dr. talking about www.google.com.  Dr. Spock returns!";
    runSentence(text, 3);

    // This would fail for "Yahoo! Research", since we don't yet know to chunk "Yahoo!"
    text = "I visited Google Research.  Dr. Spock, Ph.D., was working there and said it's an awful place!  What a waste of Ms. Pacman's last remaining life. Indeed";
    runSentence(text, 4);
  }

  private static void runSentence(String text, int num_sentences) {
    Annotation doc = new Annotation(text);
    Properties props = PropertiesUtils.asProperties(
            "annotators", "tokenize,ssplit",
             "tokenize.language", "en"
    );
    //Annotator annotator = new TokenizerAnnotator("en");
    StanfordCoreNLP pipeline = new StanfordCoreNLP(props);
    pipeline.annotate(doc);

    // now check what's up...
    List<CoreMap> sentences = doc.get(CoreAnnotations.SentencesAnnotation.class);
    assertNotNull(sentences);
    assertEquals(num_sentences, sentences.size());
    /*
    for(CoreMap s : sentences) {
      String position = s.get(SentencePositionAnnotation.class); // what's wrong here?
      System.out.print("position: ");
      System.out.println(position);
      //throw new RuntimeException(position);
    }
    */
  }

  /**
   * Checks that the before and after text of each token is exactly the
   * text between that token and its neighbors, including any newlines
   * which were tokens until the sentences were split.
   */
  private static void checkBeforeAfter(String text, int numSentences, String... properties) {
    Properties props = PropertiesUtils.asProperties(properties);
    props.setProperty("annotators", "tokenize,ssplit");
    Annotation doc = new Annotation(text);
    new StanfordCoreNLP(props).annotate(doc);

    String message = "|" + text + "| using " + props;
    assertEquals("Wrong number of sentences for " + message,
                 numSentences, doc.get(CoreAnnotations.SentencesAnnotation.class).size());
    List<CoreLabel> tokens = doc.get(CoreAnnotations.TokensAnnotation.class);
    for (int i = 0; i < tokens.size(); ++i) {
      CoreLabel token = tokens.get(i);
      int previousEnd = (i == 0) ? 0 : tokens.get(i - 1).endPosition();
      int nextBegin = (i == tokens.size() - 1) ? text.length() : tokens.get(i + 1).beginPosition();
      assertEquals("Wrong before for token " + i + " of " + message,
                   text.substring(previousEnd, token.beginPosition()),
                   token.get(CoreAnnotations.BeforeAnnotation.class));
      assertEquals("Wrong after for token " + i + " of " + message,
                   text.substring(token.endPosition(), nextBegin),
                   token.get(CoreAnnotations.AfterAnnotation.class));
    }
  }

  /**
   * The before and after text should include all of the whitespace around the
   * newlines, regardless of whether or not newlines were used to split sentences.
   */
  @Test
  public void testNewlinesBeforeAfter() {
    // the text, followed by the number of sentences for never, two, and always
    Object[][] tests = {
      { "one\ntwo",                      1, 1, 2 },
      { "one\n\ntwo",                    1, 2, 2 },
      { "one  \n  two",                  1, 1, 2 },
      { "one\n \n\ttwo\n\n\nthree four", 1, 3, 3 },
      { "one\r\n\r\ntwo",                1, 2, 2 },
      { "\n\none",                       1, 1, 1 },
      { "one\n\n",                       1, 1, 1 },
      { " \n one two \n \n",            1, 1, 1 },
      { "One.\n\nTwo.",                  2, 2, 2 },
      { "\n\n",                          0, 0, 0 },
    };
    for (Object[] test : tests) {
      String text = (String) test[0];
      for (String language : new String[]{"en", "es", "fr", "de"}) {
        checkBeforeAfter(text, (Integer) test[1], "tokenize.language", language, "ssplit.newlineIsSentenceBreak", "never");
        checkBeforeAfter(text, (Integer) test[2], "tokenize.language", language, "ssplit.newlineIsSentenceBreak", "two");
        checkBeforeAfter(text, (Integer) test[3], "tokenize.language", language, "ssplit.newlineIsSentenceBreak", "always");
        checkBeforeAfter(text, (Integer) test[3], "tokenize.language", language, "ssplit.eolonly", "true");
      }
    }
  }

  /** Both the newlines and the tags should be in the before and after text */
  @Test
  public void testNewlinesAndTagsBeforeAfter() {
    checkBeforeAfter("one\n<p>\ntwo\n</p>\n\nthree", 3,
                     "tokenize.cleanxml", "true", "ssplit.newlineIsSentenceBreak", "two");
    checkBeforeAfter("<p>\n\none\n\n</p>\n\n", 1,
                     "tokenize.cleanxml", "true", "ssplit.newlineIsSentenceBreak", "two");
  }

  /** If the tokenizer does not keep the before and after text, removing newlines should not add any */
  @Test
  public void testNewlinesNotInvertible() {
    Annotation doc = new Annotation("one\n\ntwo\n");
    Properties props = PropertiesUtils.asProperties("annotators", "tokenize,ssplit",
                                                    "tokenize.options", "invertible=false",
                                                    "ssplit.newlineIsSentenceBreak", "two");
    new StanfordCoreNLP(props).annotate(doc);
    List<CoreLabel> tokens = doc.get(CoreAnnotations.TokensAnnotation.class);
    assertEquals(2, tokens.size());
    for (CoreLabel token : tokens) {
      assertNull(token.get(CoreAnnotations.BeforeAnnotation.class));
      assertNull(token.get(CoreAnnotations.AfterAnnotation.class));
    }
  }

  @Test
  public void testSentenceSplitting() {
    String text = "Date :\n01/02/2012\nContent :\nSome words are here .\n";
    // System.out.println(text);
    Properties props = PropertiesUtils.asProperties(
            "annotators", "tokenize, ssplit",
            "ssplit.eolonly", "true",
            "tokenize.whitespace", "true"
    );
    StanfordCoreNLP pipeline = new StanfordCoreNLP(props);

    Annotation document1 = new Annotation(text);
    pipeline.annotate(document1);
    List<CoreMap> sentences = document1.get(CoreAnnotations.SentencesAnnotation.class);
    // System.out.println("* Num of sentences in text = "+sentences.size());
    // System.out.println("Sentences is " + sentences);
    assertEquals(4, sentences.size());
  }

  @Test
  public void testTokenizeNLsDoesntChangeSsplitResults() {
    String text = "This is one sentence\n\nThis is not another with default ssplit settings.";
    Properties props = PropertiesUtils.asProperties(
            "annotators", "tokenize, ssplit",
            "tokenize.options", "tokenizeNLs"
    );
    StanfordCoreNLP pipeline = new StanfordCoreNLP(props);

    Annotation document1 = new Annotation(text);
    pipeline.annotate(document1);
    List<CoreMap> sentences = document1.get(CoreAnnotations.SentencesAnnotation.class);
    assertEquals(1, sentences.size());

    // make sure that there are the correct # of tokens
    // (does NOT contain NL tokens)
    List<CoreLabel> tokens = document1.get(CoreAnnotations.TokensAnnotation.class);
    assertEquals(13, tokens.size());
  }

  @Test
  public void testDefaultNewlineIsSentenceBreakSettings() {
    String text = "This is one sentence\n\nThis is not another with default ssplit settings.";
    Properties props = PropertiesUtils.asProperties("annotators", "tokenize, ssplit");
    StanfordCoreNLP pipeline = new StanfordCoreNLP(props);

    Annotation document1 = new Annotation(text);
    pipeline.annotate(document1);
    List<CoreMap> sentences = document1.get(CoreAnnotations.SentencesAnnotation.class);
    assertEquals(1, sentences.size());

    // make sure that there are the correct # of tokens
    // (does NOT contain NL tokens)
    List<CoreLabel> tokens = document1.get(CoreAnnotations.TokensAnnotation.class);
    assertEquals(13, tokens.size());
  }

  @Test
  public void testTwoNewlineIsSentenceBreakSettings() {
    String text = "This is \none sentence\n\nThis is not another.";
    Properties props = PropertiesUtils.asProperties(
            "annotators", "tokenize, ssplit",
             "ssplit.newlineIsSentenceBreak", "two"
    );
    StanfordCoreNLP pipeline = new StanfordCoreNLP(props);

    Annotation document1 = new Annotation(text);
    pipeline.annotate(document1);
    List<CoreMap> sentences = document1.get(CoreAnnotations.SentencesAnnotation.class);
    assertEquals(2, sentences.size());

    // make sure that there are the correct # of tokens (does contain NL tokens)
    List<CoreLabel> tokens = document1.get(CoreAnnotations.TokensAnnotation.class);
    assertEquals(9, tokens.size());
  }

  @Test
  public void testTwoNewlineIsSentenceBreakTokenizeNLs() {
    String text = "This is \none sentence\n\nThis is not another.";
    Properties props = PropertiesUtils.asProperties(
            "annotators", "tokenize, ssplit",
            "tokenize.language", "en",
            "tokenize.options", "tokenizeNLs,invertible,ptb3Escaping=true",
            "ssplit.newlineIsSentenceBreak", "two"
    );
    StanfordCoreNLP pipeline = new StanfordCoreNLP(props);

    Annotation document1 = new Annotation(text);
    pipeline.annotate(document1);
    List<CoreMap> sentences = document1.get(CoreAnnotations.SentencesAnnotation.class);
    assertEquals(2, sentences.size());

    // make sure that there are the correct # of tokens (does contain NL tokens)
    List<CoreLabel> tokens = document1.get(CoreAnnotations.TokensAnnotation.class);
    assertEquals(9, tokens.size());

    List<CoreLabel> sentenceTwoTokens = sentences.get(1).get(CoreAnnotations.TokensAnnotation.class);
    String sentenceTwo = SentenceUtils.listToString(sentenceTwoTokens);
    assertEquals("Bad tokens in sentence", "This is not another .", sentenceTwo);
  }

  @Test
  public void testAlwaysNewlineIsSentenceBreakSettings() {
    String text = "This is \none sentence\n\nThis is not another.";
    String[] sents = { "This is", "one sentence", "This is not another ." };
    Properties props = PropertiesUtils.asProperties(
            "annotators", "tokenize, ssplit",
            "ssplit.newlineIsSentenceBreak", "always"
    );
    StanfordCoreNLP pipeline = new StanfordCoreNLP(props);

    Annotation document1 = new Annotation(text);
    pipeline.annotate(document1);
    List<CoreMap> sentences = document1.get(CoreAnnotations.SentencesAnnotation.class);
    assertEquals(3, sentences.size());

    // make sure that there are the correct # of tokens (count does contain NL tokens)
    List<CoreLabel> tokens = document1.get(CoreAnnotations.TokensAnnotation.class);
    assertEquals(9, tokens.size());

    for (int i = 0; i < Math.min(sents.length, sentences.size()); i++) {
      CoreMap sentence = sentences.get(i);
      String sentenceText = SentenceUtils.listToString(sentence.get(CoreAnnotations.TokensAnnotation.class));
      assertEquals("Bad sentence #" + i, sents[i], sentenceText);
    }

  }

  private static final String[] dateLineTexts =
          { "<P>\n" +
                  "GAZA, Dec. 1 (Xinhua) -- Hamas will respect any Palestinian referendum on a\n" +
                  "peaceful settlement with Israel even if the agreement was against its agenda,\n" +
                  "deposed Prime Minister of the Hamas government Ismail Haneya said Wednesday.\n" +
                  "</P>\n",
                  "\nLOS ANGELES, Dec. 31 (Xinhua) -- Body",
                  "\nCARBONDALE, United States, Dec. 13 (Xinhua) -- Body",
                  "<P>\nBRISBANE, Australia, Jan. 1(Xinhua) -- Body.</P>",
                  "\nRIO DE JANEIRO, Dec. 31 (Xinhua) -- Body",
                  "\nPORT-AU-PRINCE, Jan. 1 (Xinhua) -- Body",
                  "\nWASHINGTON, May 12 (AFP) -- Body",
                  "\nPanama  City,  Sept. 8 (CNA) -- Body",
                  "\nUNITED NATIONS, April 3 (Xinhua) -- The",
                  "<P>\nSAN FRANCISCO - California\n</P>",
                  "<P>\nRIO DE JANEIRO - Edward J. Snowden\n</P>",
                  "<P>\nPARETS DEL VALLÈS, Spain - From\n</P>",
          };

  private static final String[] dateLineTokens =
          { "GAZA , Dec. 1 -LRB- Xinhua -RRB- --",
                  "LOS ANGELES , Dec. 31 -LRB- Xinhua -RRB- --",
                  "CARBONDALE , United States , Dec. 13 -LRB- Xinhua -RRB- --",
                  "BRISBANE , Australia , Jan. 1 -LRB- Xinhua -RRB- --",
                  "RIO DE JANEIRO , Dec. 31 -LRB- Xinhua -RRB- --",
                  "PORT-AU-PRINCE , Jan. 1 -LRB- Xinhua -RRB- --",
                  "WASHINGTON , May 12 -LRB- AFP -RRB- --",
                  "Panama City , Sept. 8 -LRB- CNA -RRB- --",
                  "UNITED NATIONS , April 3 -LRB- Xinhua -RRB- --",
                  "SAN FRANCISCO -",
                  "RIO DE JANEIRO -",
                  "PARETS DEL VALLÈS , Spain -",
          };

  /** Test whether you can separate off a dateline as a separate sentence using ssplit.boundaryMultiTokenRegex. */
  @Test
  public void testDatelineSeparation() {
    Properties props = PropertiesUtils.asProperties(
            "annotators", "tokenize, cleanxml, ssplit",
            "tokenize.language", "en",
            "tokenize.options", "ptb3Escaping=true",
            "ssplit.newlineIsSentenceBreak", "two",
            "ssplit.boundaryMultiTokenRegex",
            "( /\\*NL\\*/ /\\p{Lu}[-\\p{L}]+/+ /,/ ( /[-\\p{L}]+/+ /,/ )? " +
                    "/\\p{Lu}\\p{Ll}{2,5}\\.?/ /[1-3]?[0-9]/ /-LRB-/ /\\p{Lu}\\p{L}+/ /-RRB-/ /--/ | " +
                    "/\\*NL\\*/ /\\p{Lu}[-\\p{Lu}]+/+ ( /,/ /[-\\p{L}]+/+ )? /-/ )");
    StanfordCoreNLP pipeline = new StanfordCoreNLP(props);

    assertEquals("Bad test data", dateLineTexts.length, dateLineTokens.length);
    for (int i = 0; i < dateLineTexts.length; i++) {
      Annotation document1 = new Annotation(dateLineTexts[i]);
      pipeline.annotate(document1);
      List<CoreMap> sentences = document1.get(CoreAnnotations.SentencesAnnotation.class);

      // for (CoreMap sentence : sentences) {
      //   String sentenceText = SentenceUtils.listToString(sentence.get(CoreAnnotations.TokensAnnotation.class));
      //   System.err.println(sentenceText);
      // }
      assertEquals("For " + dateLineTexts[i] + " annotation is " + document1, 2, sentences.size());

      List<CoreLabel> sentenceOneTokens = sentences.get(0).get(CoreAnnotations.TokensAnnotation.class);
      String sentenceOne = SentenceUtils.listToString(sentenceOneTokens);
      assertEquals("Bad tokens in dateline", dateLineTokens[i], sentenceOne);
    }
  }

  private static final String[] dateLineSpanishTexts =
          { "<P>\n" +
                  "\nEL CAIRO, 30 jun (Xinhua) -- Al menos una persona.\n",
                  "\nMONTEVIDEO, 1 jul (Xinhua) -- Los diarios uruguayos",
                  "\nRIO DE JANEIRO, 30 jun (Xinhua) -- La selección brasileña",
                  "\nSALVADOR DE BAHIA, Brasil, 30 jun (Xinhua) -- La selección italiana",
                  "\nLA HAYA, 31 dic (Xinhua) -- Dos candidatos holandeses",
                  "\nJERUSALEN, 1 ene (Xinhua) -- El presidente de Israel",
                  "\nCANBERRA (Xinhua) -- El calentamiento oceánico",

          };

  private static final String[] dateLineSpanishTokens =
          { "EL CAIRO , 30 jun -LRB- Xinhua -RRB- --",
                  "MONTEVIDEO , 1 jul -LRB- Xinhua -RRB- --",
                  "RIO DE JANEIRO , 30 jun -LRB- Xinhua -RRB- --",
                  "SALVADOR DE BAHIA , Brasil , 30 jun -LRB- Xinhua -RRB- --",
                  "LA HAYA , 31 dic -LRB- Xinhua -RRB- --",
                  "JERUSALEN , 1 ene -LRB- Xinhua -RRB- --",
                  "CANBERRA -LRB- Xinhua -RRB- --",
          };

  /** Test whether you can separate off a dateline as a separate sentence using ssplit.boundaryMultiTokenRegex. */
  @Test
  public void testSpanishDatelineSeparation() {
    Properties props = PropertiesUtils.asProperties(
            "annotators", "tokenize, cleanxml, ssplit",
            "tokenize.language", "es",
            "tokenize.options", "tokenizeNLs,ptb3Escaping=true",
            "ssplit.newlineIsSentenceBreak", "two",
            "ssplit.boundaryMultiTokenRegex",
            "/\\*NL\\*/ /\\p{Lu}[-\\p{L}]+/+ ( /,/  /[-\\p{L}]+/+ )? " +
                    "( /,/ /[1-3]?[0-9]/ /\\p{Ll}{3,3}/ )? /-LRB-/ /\\p{Lu}\\p{L}+/ /-RRB-/ /--/"
    );
    StanfordCoreNLP pipeline = new StanfordCoreNLP(props);

    assertEquals("Bad test data", dateLineSpanishTexts.length, dateLineSpanishTokens.length);
    for (int i = 0; i < dateLineSpanishTexts.length; i++) {
      Annotation document1 = new Annotation(dateLineSpanishTexts[i]);
      pipeline.annotate(document1);
      List<CoreMap> sentences = document1.get(CoreAnnotations.SentencesAnnotation.class);

      assertEquals("For " + dateLineSpanishTexts[i] + " annotation is " + document1, 2, sentences.size());

      List<CoreLabel> sentenceOneTokens = sentences.get(0).get(CoreAnnotations.TokensAnnotation.class);
      String sentenceOne = SentenceUtils.listToString(sentenceOneTokens);
      assertEquals("Bad tokens in dateline", dateLineSpanishTokens[i], sentenceOne);
    }
  }



  private static final String kbpDocument =
          "<DOC    id=\"ENG_NW_001278_20130413_F00012OVI\">\n" +
                  "<DATE_TIME>2013-04-13T04:49:26</DATE_TIME>\n" +
                  "<HEADLINE>\n" +
                  "Urgent: powerful quake jolts western Japan\n" +
                  "</HEADLINE>\n" +
                  "<AUTHOR>马兴华</AUTHOR>\n" +
                  "<TEXT>\n" +
                  "Urgent: powerful quake jolts western Japan\n" +
                  "\n" +
                  "Urgent: powerful quake jolts western Japan\n" +
                  "\n" +
                  "OSAKA, April 13 (Xinhua) -- A powerful earthquake stroke a wide area in Japan's Kinki region in western Japan early Saturday. The quake was strongly felt in Osaka. Enditem\n" +
                  "</TEXT>\n" +
                  "</DOC>\n";

  private static final String[] kbpSentences = {
          "Urgent : powerful quake jolts western Japan",
          "Urgent : powerful quake jolts western Japan",
          "Urgent : powerful quake jolts western Japan",
          "OSAKA , April 13 -LRB- Xinhua -RRB- --", "" +
          "A powerful earthquake stroke a wide area in Japan 's Kinki region in western Japan early Saturday .",
          "The quake was strongly felt in Osaka .",
          "Enditem",
  };


  /** Test written in 2017 to debug why the KBP setup doesn't work once you introduce newlineIsSentenceBreak=two.
   *  Now fixed.
   */
  @Test
  public void testKbpWorks() {
    Properties props = PropertiesUtils.asProperties(
            "annotators", "tokenize, cleanxml, ssplit",
            "tokenize.language", "en",
            "tokenize.options", "tokenizeNLs,invertible,ptb3Escaping=true",
            "ssplit.newlineIsSentenceBreak", "two",
            "ssplit.tokenPatternsToDiscard", "\\n,\\*NL\\*",
            "ssplit.boundaryMultiTokenRegex",
            "( /\\*NL\\*/ /\\p{Lu}[-\\p{L}]+/+ /,/ ( /[-\\p{L}]+/+ /,/ )? " +
                    "/\\p{Lu}\\p{Ll}{2,5}\\.?/ /[1-3]?[0-9]/ /-LRB-/ /\\p{Lu}\\p{L}+/ /-RRB-/ /--/ | " +
                    "/\\*NL\\*/ /\\p{Lu}[-\\p{Lu}]+/+ ( /,/ /[-\\p{L}]+/+ )? /-/ )",
            "clean.xmltags", "headline|dateline|text|post",
            "clean.singlesentencetags", "HEADLINE|DATELINE|SPEAKER|POSTER|POSTDATE",
            "clean.sentenceendingtags", "P|POST|QUOTE",
            "clean.turntags", "TURN|POST|QUOTE",
            "clean.speakertags", "SPEAKER|POSTER",
            "clean.docidtags", "DOCID",
            "clean.datetags", "DATETIME|DATE|DATELINE",
            "clean.doctypetags", "DOCTYPE",
            "clean.docAnnotations", "docID=doc[id],doctype=doc[type],docsourcetype=doctype[source]",
            "clean.sectiontags", "HEADLINE|DATELINE|POST",
            "clean.sectionAnnotations", "sectionID=post[id],sectionDate=post[date|datetime],sectionDate=postdate,author=post[author],author=poster",
            "clean.quotetags", "quote",
            "clean.quoteauthorattributes", "orig_author",
            "clean.tokenAnnotations", "link=a[href],speaker=post[author],speaker=quote[orig_author]"
    );
    StanfordCoreNLP pipeline = new StanfordCoreNLP(props);

    Annotation document1 = new Annotation(kbpDocument);
    pipeline.annotate(document1);
    List<CoreMap> sentences = document1.get(CoreAnnotations.SentencesAnnotation.class);

    for (int i = 0; i < Math.min(kbpSentences.length, sentences.size()); i++) {
      CoreMap sentence = sentences.get(i);
      String sentenceText = SentenceUtils.listToString(sentence.get(CoreAnnotations.TokensAnnotation.class));
      assertEquals("Bad sentence #" + i, kbpSentences[i], sentenceText);
    }

    assertEquals("Bad total number of sentences", kbpSentences.length, sentences.size());
  }


  private static final String kbpSpanishDocument =
          "<DOC    id=\"SPA_NW_001278_20130701_F00013T62\">\n" +
                  "<DATE_TIME>2013-07-01T03:06:44</DATE_TIME>\n" +
                  "<HEADLINE>\n" +
                  "Muere una persona y 37 resultan heridas en manifestación contra presidente egipcio\n" +
                  "</HEADLINE>\n" +
                  "<AUTHOR/>\n" +
                  "<TEXT>\n" +
                  "Muere una persona y 37 resultan heridas en manifestación contra presidente egipcio\n" +
                  "\n" +
                  "EL CAIRO, 30 jun (Xinhua) -- Al menos una persona murió y 37 resultaron heridas hoy en un ataque armado lanzado en una protesta contra el presidente de Egipto, Mohamed Morsi, en Beni Suef, al sur de la capital egipcia de El Cairo, informó la agencia estatal de noticias MENA. Fin\n" +
                  "</TEXT>\n" +
                  "</DOC>\n";

  private static final String[] kbpSpanishSentences = {
          "Muere una persona y 37 resultan heridas en manifestación contra presidente egipcio",
          "Muere una persona y 37 resultan heridas en manifestación contra presidente egipcio",
          "EL CAIRO , 30 jun -LRB- Xinhua -RRB- --",
          "Al menos una persona murió y 37 resultaron heridas hoy en un ataque armado lanzado en una protesta contra el presidente de Egipto , Mohamed Morsi , en Beni Suef , al sur de la capital egipcia de El Cairo , informó la agencia estatal de noticias MENA .",
          "Fin",
  };


  /** Test written in 2017 to debug why the KBP setup doesn't work once you introduce newlineIsSentenceBreak=two.
   *  Somehow it fell apart with Angel's complex configuration option, stuck in forced wait. */
  @Test
  public void testKbpSpanishWorks() {
    Properties props = PropertiesUtils.asProperties(
            "annotators", "tokenize, cleanxml, ssplit",
            "tokenize.language", "es",
            "tokenize.options", "tokenizeNLs,ptb3Escaping=true",
            "ssplit.newlineIsSentenceBreak", "two",
            "ssplit.tokenPatternsToDiscard", "\\n,\\*NL\\*",
            "ssplit.boundaryMultiTokenRegex",
            "/\\*NL\\*/ /\\p{Lu}[-\\p{L}]+/+ /,/ ( /[-\\p{L}]+/+ /,/ )? " +
                    "/[1-3]?[0-9]/ /\\p{Ll}{3,5}/ /-LRB-/ /\\p{Lu}\\p{L}+/ /-RRB-/ /--/",
            "clean.xmltags", "headline|text|post",
            "clean.singlesentencetags", "HEADLINE|AUTHOR",
            "clean.sentenceendingtags", "TEXT|POST|QUOTE",
            "clean.turntags", "POST|QUOTE",
            "clean.speakertags", "AUTHOR",
            "clean.datetags", "DATE_TIME",
            "clean.doctypetags", "DOC",
            "clean.docAnnotations", "docID=doc[id]",
            "clean.sectiontags", "HEADLINE|POST",
            "clean.sectionAnnotations", "sectionID=post[id],sectionDate=post[datetime],author=post[author]",
            "clean.quotetags", "quote",
            "clean.quoteauthorattributes", "orig_author",
            "clean.tokenAnnotations", "link=a[href],speaker=post[author],speaker=quote[orig_author]"
    );
    StanfordCoreNLP pipeline = new StanfordCoreNLP(props);

    Annotation document1 = new Annotation(kbpSpanishDocument);
    pipeline.annotate(document1);
    List<CoreMap> sentences = document1.get(CoreAnnotations.SentencesAnnotation.class);

    for (int i = 0; i < Math.min(kbpSpanishSentences.length, sentences.size()); i++) {
      CoreMap sentence = sentences.get(i);
      String sentenceText = SentenceUtils.listToString(sentence.get(CoreAnnotations.TokensAnnotation.class));
      assertEquals("Bad sentence #" + i, kbpSpanishSentences[i], sentenceText);
    }

    assertEquals("Bad total number of sentences", kbpSpanishSentences.length, sentences.size());
  }

}
