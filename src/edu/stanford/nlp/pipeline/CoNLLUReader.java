package edu.stanford.nlp.pipeline;

import edu.stanford.nlp.international.Language;
import edu.stanford.nlp.io.IOUtils;
import edu.stanford.nlp.io.RuntimeIOException;
import edu.stanford.nlp.ling.*;
import edu.stanford.nlp.semgraph.*;
import edu.stanford.nlp.trees.*;
import edu.stanford.nlp.trees.ud.CoNLLUFeatures;
import edu.stanford.nlp.util.*;

import java.io.*;
import java.util.*;
import java.util.stream.*;
import java.util.regex.*;

/**
 * A class for reading in CoNLL-U data and creating Annotations.
 *
 * @author Jason Bolton
 */

public class CoNLLUReader {

  /**
   * field constants
   **/
  // TODO: read sent_id?
  public static final int CoNLLU_IndexField = 0;
  public static final int CoNLLU_WordField = 1;
  public static final int CoNLLU_LemmaField = 2;
  public static final int CoNLLU_UPOSField = 3;
  public static final int CoNLLU_XPOSField = 4;
  public static final int CoNLLU_FeaturesField = 5;
  public static final int CoNLLU_GovField = 6;
  public static final int CoNLLU_RelnField = 7;
  public static final int CoNLLU_EnhancedField = 8;
  public static final int CoNLLU_MiscField = 9;

  /** How many columns a line of this file is read as, 10 plus any extras */
  public final int columnCount;

  /**
   * The line number of a line read without one being tracked
   *<br>
   * A sentence built by hand, rather than read from a file, has no line
   * numbers to give its words.
   */
  public static final int UNKNOWN_LINE_NUMBER = -1;

  /**
   * patterns to match in CoNLL-U file
   **/
  public static final Pattern COMMENT_LINE = Pattern.compile("^#.*");
  // a newdoc line is normally followed by an id, as in
  // "# newdoc id = reviews-091234", but the bare form is also legal.
  // the optional whitespace keeps "# newdocument" from matching
  public static final Pattern DOCUMENT_LINE = Pattern.compile("^# newdoc(\\s.*)?$");
  public static final Pattern MWT_LINE = Pattern.compile("^[0-9]+-[0-9]+.*");
  public static final Pattern TOKEN_LINE = Pattern.compile("^[0-9]+\t.*");
  public static final Pattern EMPTY_LINE = Pattern.compile("^[0-9]+[.][0-9]+\t.*");

  /** The kinds of line a CoNLL-U file is made of */
  enum LineType {
    COMMENT, MWT, TOKEN, EMPTY, OTHER
  }

  /**
   * Which kind of line this is, decided from its first few characters.
   *<br>
   * A comment starts with #.  The rest all start with an index: digits
   * followed by - for the range of an MWT, . for an empty word, or a tab
   * for a plain token.  Anything else, such as the blank line which ends
   * a sentence, is OTHER.
   */
  static LineType classifyLine(String line) {
    if (line.isEmpty()) {
      return LineType.OTHER;
    }
    if (line.charAt(0) == '#') {
      return LineType.COMMENT;
    }
    int idx = digitRunEnd(line, 0);
    if (idx == 0 || idx >= line.length()) {
      return LineType.OTHER;
    }
    char separator = line.charAt(idx);
    if (separator == '\t') {
      return LineType.TOKEN;
    }
    if (separator == '-') {
      // an MWT is digits-digits, with no constraint on what follows
      return digitRunEnd(line, idx + 1) > idx + 1 ? LineType.MWT : LineType.OTHER;
    }
    if (separator == '.') {
      // an empty word is digits.digits, and then a tab
      int end = digitRunEnd(line, idx + 1);
      if (end > idx + 1 && end < line.length() && line.charAt(end) == '\t') {
        return LineType.EMPTY;
      }
    }
    return LineType.OTHER;
  }

  /** The index just past the run of digits starting at start, which may be start itself */
  private static int digitRunEnd(String line, int start) {
    int idx = start;
    while (idx < line.length() && line.charAt(idx) >= '0' && line.charAt(idx) <= '9') {
      ++idx;
    }
    return idx;
  }

  /**
   * shorthands for CoreAnnotations
   **/
  public static final Map<String, String> classShorthandToFull;

  static {
    Map<String, String> shorthands = new HashMap<>();
    shorthands.put("CoreAnnotations", "edu.stanford.nlp.ling.");
    shorthands.put("SemanticGraphCoreAnnotations", "edu.stanford.nlp.semgraph.");
    shorthands.put("SentimentCoreAnnotations", "edu.stanford.nlp.sentiment.");
    classShorthandToFull = Collections.unmodifiableMap(shorthands);
  }

  /**
   * Mappings for extra columns.
   * <p>
   * Column at index x gets mapped to extraColumns.get(x)
   * <p>
   * By default index 10 = NamedEntityTagAnnotation
   * <p>
   * If any columns are specified in the properties this
   * default will be ignored
   * *
   * To specify arbitrary CoreAnnotations, use the conllu.extraColumns
   * property, which should be a comma separated list of String
   * representations of the class names
   * <p>
   * The constructor will try to interpret the String as a known
   * CoreAnnotation
   * <p>
   * e.g. SentimentCoreAnnotations.SentimentClass ->
   * edu.stanford.nlp.sentiment.SentimentCoreAnnotation.SentimentClass
   * <p>
   * But for completely custom CoreAnnotations the full class name must be used
   * <p>
   * example:
   * <p>
   * conllu.extraColumns = CoreAnnotations.TrueCaseAnnotation,CoreAnnotations.CategoryAnnotation
   */
  private final Map<Integer, Class<? extends CoreAnnotation<String>>> extraColumns = new HashMap<>();

  public CoNLLUReader() {
    this(new Properties());
  }

  public CoNLLUReader(Properties props) {
    // set up defaults for extraColumns
    if (props.getProperty("conllu.extraColumns", "").equals("")) {
      extraColumns.put(10, CoreAnnotations.NamedEntityTagAnnotation.class);
    } else {
      int extraColumnIndex = 10;
      for (String className : props.getProperty("conllu.extraColumns").split(",")) {
        extraColumns.put(extraColumnIndex, findExtraColumnClass(className.trim()));
        ++extraColumnIndex;
      }
    }
    columnCount = 10 + extraColumns.size();
  }

  /**
   * The CoreAnnotation named by one piece of the conllu.extraColumns property.
   *<br>
   * A name may be a full class name, or one of the shorthands such as
   * CoreAnnotations.TrueCaseAnnotation, where the first piece names a
   * class listed in classShorthandToFull and supplies the package.
   *<br>
   * These annotations are classes nested inside another class, which
   * Class.forName wants written with a $ rather than a dot.  The name is
   * tried as given first, so that a full name which already uses a $ works
   * as well as one written the way it would be written in Java.
   */
  @SuppressWarnings("unchecked")
  static Class<? extends CoreAnnotation<String>> findExtraColumnClass(String className) {
    int firstDot = className.indexOf('.');
    if (firstDot >= 0) {
      String packageName = classShorthandToFull.get(className.substring(0, firstDot));
      if (packageName != null) {
        className = packageName + className.substring(0, firstDot) + '$' + className.substring(firstDot + 1);
      }
    }
    Class<?> clazz;
    try {
      clazz = Class.forName(className);
    } catch (ClassNotFoundException e) {
      // a name which already has a $ in it has been given one by the
      // shorthand above, and replacing a dot as well would only break the
      // package it is in
      int lastDot = className.indexOf('$') < 0 ? className.lastIndexOf('.') : -1;
      if (lastDot < 0) {
        throw new RuntimeClassNotFoundException(e);
      }
      try {
        clazz = Class.forName(className.substring(0, lastDot) + '$' + className.substring(lastDot + 1));
      } catch (ClassNotFoundException e2) {
        throw new RuntimeClassNotFoundException(e);
      }
    }
    if (!CoreAnnotation.class.isAssignableFrom(clazz)) {
      throw new IllegalArgumentException("Cannot use " + clazz.getName() +
                                         " as an extra column: it is not a CoreAnnotation");
    }
    return (Class<? extends CoreAnnotation<String>>) clazz;
  }

  // TODO: is there a better place for this?
  public static String unescapeSpacesAfter(String escaped) {
    int idx = 0;
    StringBuilder unescaped = new StringBuilder();
    while (idx < escaped.length()) {
      if (escaped.charAt(idx) != '\\') {
        unescaped.append(escaped.charAt(idx));
        ++idx;
        continue;
      }
      if (idx + 2 <= escaped.length()) {
        String piece = escaped.substring(idx, idx + 2);
        if (piece.equals("\\s")) {
          unescaped.append(' ');
          idx += 2;
          continue;
        } else if (piece.equals("\\t")) {
          unescaped.append('\t');
          idx += 2;
          continue;
        } else if (piece.equals("\\r")) {
          unescaped.append('\r');
          idx += 2;
          continue;
        } else if (piece.equals("\\n")) {
          unescaped.append('\n');
          idx += 2;
          continue;
        } else if (piece.equals("\\p")) {
          unescaped.append('|');
          idx += 2;
          continue;
        } else if (piece.equals("\\\\")) {
          unescaped.append('\\');
          idx += 2;
          continue;
        }
      }
      if (idx + 6 <= escaped.length()) {
        String piece = escaped.substring(idx, idx + 6);
        if (piece.equals("\\u00A0")) {
          unescaped.append(' ');
          idx += 6;
          continue;
        }
      }
      unescaped.append(escaped.charAt(idx));
      ++idx;
    }
    return unescaped.toString();
  }

  public static String miscToSpaceAfter(Map<String, String> miscKeyValues) {
    String spaceAfter = miscKeyValues.get("SpaceAfter");
    if (spaceAfter != null) {
      if (spaceAfter.equals("No") || spaceAfter.equals("no")) {
        return "";
      } else if (spaceAfter.equals("No~")) {
        // a random data bug in UD 2.11 Russian-Taiga
        return "";
      } else {
        return " ";
      }
    }

    String spacesAfter = miscKeyValues.get("SpacesAfter");
    if (spacesAfter != null) {
      return unescapeSpacesAfter(spacesAfter);
    }

    return " ";
  }

  /**
   * class to store info for a CoNLL-U document
   **/
  public static class CoNLLUDocument {
    /**
     * sentences for this doc
     **/
    public final List<CoNLLUSentence> sentences = new ArrayList<>();

    /**
     * full doc text
     *<br>
     * A StringBuilder, as the text is accumulated a token at a time
     **/
    public final StringBuilder docText = new StringBuilder();

    public CoNLLUDocument() {
      sentences.add(new CoNLLUSentence());
    }

    /**
     * Get the last sentence
     **/
    public CoNLLUSentence lastSentence() {
      return sentences.get(sentences.size() - 1);
    }

    /**
     * True if any word has been read into this document
     *<br>
     * The comments which come before the first word of a document are read
     * before it is known which document they belong to, so they do not
     * count as the document having been started.
     **/
    public boolean hasWords() {
      for (CoNLLUSentence sentence : sentences) {
        if (sentence.hasWords()) {
          return true;
        }
      }
      return false;
    }

    /**
     * Drop the sentence at the end unless it has words in it
     *<br>
     * A sentence is created to catch the lines after a blank line, so at
     * the end of a document there is usually one left over with nothing in
     * it.  A file which stops without a final blank line has no such
     * leftover, and then the last sentence is real and is kept.
     *<br>
     * Words rather than lines decide it, so that a comment left dangling
     * after the last sentence does not become a sentence of its own with
     * nothing in it.  Reading the file one sentence at a time would never
     * produce such a sentence, and the two ways of reading a file agree.
     **/
    public void removeTrailingEmptySentence() {
      if (!sentences.isEmpty() && !lastSentence().hasWords()) {
        sentences.remove(sentences.size() - 1);
      }
    }
  }

  /**
   * class to store info for a CoNLL-U sentence
   **/
  public static class CoNLLUSentence {

    // the token lines
    public final List<String> tokenLines = new ArrayList<>();
    // the line of the file each token line came from, counting every line
    // from 1, so a word can be pointed back at where it was written
    public final List<Integer> tokenLineNumbers = new ArrayList<>();
    // in case the enhanced dependencies have empty words
    public final List<String> emptyLines = new ArrayList<>();
    // the line of the file each empty word line came from
    public final List<Integer> emptyLineNumbers = new ArrayList<>();
    // data for the sentence contained in # key values
    // "# sent_id = weblog-0003" is stored as sent_id -> weblog-0003
    public final Map<String, String> sentenceData = new HashMap<>();
    // all of the comments, including the ones that showed up in sentenceData
    public final List<String> comments = new ArrayList<>();
    // map indices in token list to mwt data if there is any
    final Map<Integer, Integer> mwtData = new HashMap<>();
    // mwt tokens
    final List<String> mwtTokens = new ArrayList<>();
    // mwt misc info
    final List<String> mwtMiscs = new ArrayList<>();
    // mwt feats, such as Typo=Yes
    final List<String> mwtFeats = new ArrayList<>();
    // indexes of last CoreLabel for each MWT
    final List<Integer> mwtLastCoreLabels = new ArrayList<>();

    /**
     * How to refer to this sentence when reporting a line which cannot be read
     **/
    public String description() {
      String sentId = sentenceData.get("sent_id");
      return sentId == null ? "a sentence with no sent_id" : "sentence " + sentId;
    }

    /**
     * True if no line has been read into this sentence yet
     **/
    public boolean isEmpty() {
      return tokenLines.isEmpty() && emptyLines.isEmpty() && comments.isEmpty() && mwtTokens.isEmpty();
    }

    /**
     * True if any word has been read into this sentence
     *<br>
     * Comments on their own are not a sentence: CoNLL-U gives every
     * sentence at least one word.
     **/
    public boolean hasWords() {
      return !tokenLines.isEmpty() || !emptyLines.isEmpty();
    }

    /**
     * Process line for current sentence.  Return true if processing empty line (indicating sentence end)
     **/
    public boolean processLine(String line) {
      return processLine(line, classifyLine(line), UNKNOWN_LINE_NUMBER);
    }

    /**
     * Process a line whose kind has already been decided by the caller
     **/
    public boolean processLine(String line, LineType lineType) {
      return processLine(line, lineType, UNKNOWN_LINE_NUMBER);
    }

    /**
     * Process a line, remembering which line of the file it came from
     *<br>
     * The numbers are kept beside the lines rather than in them, and one
     * is recorded whether or not the caller knew it, so that
     * tokenLineNumbers and emptyLineNumbers stay as long as the lists they
     * go with.
     **/
    public boolean processLine(String line, LineType lineType, int lineNumber) {
      switch (lineType) {
      case COMMENT:
        addSentenceData(line);
        return false;
      case MWT:
        addMWTData(line, lineNumber);
        return false;
      case TOKEN:
        tokenLines.add(line);
        tokenLineNumbers.add(lineNumber);
        return false;
      case EMPTY:
        emptyLines.add(line);
        emptyLineNumbers.add(lineNumber);
        return false;
      default:
        return true;
      }
    }

    /**
     * Add sentence data for this sentence
     **/
    public void addSentenceData(String sentenceDataLine) {
      int equals = sentenceDataLine.indexOf('=');
      if (equals >= 0 && !sentenceDataLine.isEmpty() && sentenceDataLine.charAt(0) == '#') {
        // the # and the spaces around the = are how the line is written,
        // not part of the key or of the value.  only the first = is a
        // separator, so a value may contain one of its own
        String key = sentenceDataLine.substring(1, equals).trim();
        String value = sentenceDataLine.substring(equals + 1).trim();
        sentenceData.put(key, value);
      }
      comments.add(sentenceDataLine);
    }

    /**
     * Add mwt data for this mwt line
     **/
    void addMWTData(String mwtDataLine, int lineNumber) {
      String[] mwtFields = mwtDataLine.split("\t");
      checkColumnCount(mwtFields, this, lineNumber);
      String[] mwtRange = mwtFields[CoNLLU_IndexField].split("-");
      String mwtText = mwtFields[CoNLLU_WordField];
      int mwtStart = Integer.parseInt(mwtRange[0]);
      int mwtEnd = Integer.parseInt(mwtRange[1]);
      for (int i = mwtStart - 1; i < mwtEnd; i++) {
        mwtData.put(i, mwtTokens.size());
      }
      mwtTokens.add(mwtText);
      mwtMiscs.add(mwtFields[CoNLLU_MiscField]);
      mwtFeats.add(mwtFields[CoNLLU_FeaturesField]);
      mwtLastCoreLabels.add(mwtEnd - 1);
    }
  }

  /**
   * Read a CoNLL-U file and generate a list of Annotations
   **/
  public List<Annotation> readCoNLLUFile(String filePath) throws IOException {
    List<CoNLLUDocument> docs = readCoNLLUFileCreateCoNLLUDocuments(filePath);
    return docs.stream().map(doc -> convertCoNLLUDocumentToAnnotation(doc)).collect(Collectors.toList());
  }

  /**
   * Read a CoNLL-U file and generate a list of CoNLLUDocument objects
   **/
  public List<CoNLLUDocument> readCoNLLUFileCreateCoNLLUDocuments(String filePath) throws IOException {
    List<CoNLLUDocument> docs = new ArrayList<>();
    docs.add(new CoNLLUDocument());
    // the reader is closed here rather than left for the garbage collector
    // to get to, since reading a directory of treebanks would otherwise
    // hold a file open for each one of them
    // every line of the file is counted, blank lines and comments
    // included, so that a line number here is the line a text editor would
    // take you to
    int lineNumber = 0;
    try (BufferedReader reader = IOUtils.readerFromString(filePath)) {
      // process lines
      for (String line : IOUtils.getLineIterable(reader, false)) {
        ++lineNumber;
        LineType lineType = classifyLine(line);
        // if start of a new doc, reset for a new doc
        // only a comment can be a newdoc line, so the rest are not tested at all
        if (lineType == LineType.COMMENT && DOCUMENT_LINE.matcher(line).matches()) {
          CoNLLUDocument current = docs.get(docs.size() - 1);
          // a newdoc before any word of the file names the document which
          // is already open, rather than asking for another one after it
          if (current.hasWords()) {
            CoNLLUDocument next = new CoNLLUDocument();
            CoNLLUSentence pending = current.lastSentence();
            if (!pending.hasWords()) {
              // the sentence waiting for lines holds only the comments read
              // since the last one ended, and a comment written above a
              // newdoc line belongs to the document that line opens
              current.sentences.remove(current.sentences.size() - 1);
              next.sentences.set(0, pending);
            }
            docs.add(next);
          }
        }
        // read in current line
        boolean endSentence = docs.get(docs.size() - 1).lastSentence().processLine(line, lineType, lineNumber);
        // if sentence is over, add sentence to doc, reset for new sentence
        // a run of blank lines, or comments which no words follow, do not
        // make a sentence of their own: a second blank line finds a sentence
        // with nothing in it and leaves it to be filled, and comments carry
        // over to the next sentence which does have words
        if (endSentence && docs.get(docs.size() - 1).lastSentence().hasWords()) {
          docs.get(docs.size() - 1).sentences.add(new CoNLLUSentence());
        }
      }
    }
    docs.get(docs.size() - 1).removeTrailingEmptySentence();
    return docs;
  }

  /**
   * The sentences of a CoNLL-U file, one at a time, without holding the file in memory.
   *<br>
   * The sentences are exactly the ones readCoNLLUFile builds, with the
   * same words, offsets, graphs and comments.  What is not here is the
   * document: an Annotation's own TextAnnotation and TokensAnnotation are
   * the whole document's, and cannot be known until its last sentence has
   * been read.  Everything a sentence carries is available as it arrives.
   *<br>
   * The iterator holds the file open, so it is closed when it runs out of
   * sentences, and it is Closeable for the times it does not:
   *<br>
   * {@code try (SentenceIterator sentences = reader.sentenceIterator(path)) { ... } }
   */
  public SentenceIterator sentenceIterator(String filePath) throws IOException {
    return new SentenceIterator(filePath);
  }

  public class SentenceIterator implements Iterator<CoreMap>, Closeable {
    private final BufferedReader reader;
    private final Iterator<String> lines;
    private int lineNumber = 0;

    // only the document's running text is used here.  its list of
    // sentences is left alone, so that the sentences already handed out
    // can be collected rather than piling up in it
    private CoNLLUDocument document;
    private CoNLLUSentence sentence;
    private boolean documentHasSentences;
    private int sentenceIdx;
    private int documentTokenIdx;
    private CoreLabel previousToken;

    private CoreMap next;
    private boolean closed;

    private SentenceIterator(String filePath) throws IOException {
      this.reader = IOUtils.readerFromString(filePath);
      this.lines = IOUtils.getLineIterable(reader, false).iterator();
      this.sentence = new CoNLLUSentence();
      startDocument();
      this.next = readSentence();
    }

    private void startDocument() {
      document = new CoNLLUDocument();
      documentHasSentences = false;
      sentenceIdx = 0;
      documentTokenIdx = 0;
      previousToken = null;
    }

    /** Has any word been read into the document currently open? */
    private boolean documentHasWords() {
      return documentHasSentences || sentence.hasWords();
    }

    /** Turn the sentence just read into a CoreMap and get ready for the next */
    private CoreMap finishSentence() {
      CoreMap converted = convertCoNLLUSentenceToCoreMap(document, sentence, sentenceIdx);
      documentTokenIdx = attachDocumentAnnotations(converted, sentenceIdx, documentTokenIdx, previousToken, null);
      previousToken = lastToken(converted);
      ++sentenceIdx;
      documentHasSentences = true;
      sentence = new CoNLLUSentence();
      return converted;
    }

    /**
     * Read lines until a sentence is complete, or the file runs out
     *<br>
     * The decisions here are the ones readCoNLLUFileCreateCoNLLUDocuments
     * makes: a newdoc line opens a document unless nothing has been read
     * into the one already open, a blank line ends a sentence which has
     * words in it, and a file which stops without a blank line still ends
     * the sentence it was in the middle of.
     */
    private CoreMap readSentence() {
      while (lines.hasNext()) {
        String line = lines.next();
        ++lineNumber;
        LineType lineType = classifyLine(line);
        CoreMap finished = null;
        if (lineType == LineType.COMMENT && DOCUMENT_LINE.matcher(line).matches() && documentHasWords()) {
          // a sentence still being read when the newdoc arrives belongs to
          // the document which is ending, not to the one being opened.  a
          // sentence holding only comments is the other way about, and is
          // carried over by being left alone
          if (sentence.hasWords()) {
            finished = finishSentence();
          }
          startDocument();
        }
        if (sentence.processLine(line, lineType, lineNumber) && sentence.hasWords()) {
          finished = finishSentence();
        }
        if (finished != null) {
          return finished;
        }
      }
      if (sentence.hasWords()) {
        return finishSentence();
      }
      closeQuietly();
      return null;
    }

    private void closeQuietly() {
      try {
        close();
      } catch (IOException e) {
        throw new RuntimeIOException(e);
      }
    }

    @Override
    public boolean hasNext() {
      return next != null;
    }

    @Override
    public CoreMap next() {
      if (next == null) {
        throw new NoSuchElementException();
      }
      CoreMap current = next;
      next = readSentence();
      return current;
    }

    /**
     * The file is closed once, whether by running out of sentences or by the caller
     *<br>
     * A closed iterator has no more sentences to give, so that a caller
     * which stops partway through and closes it does not then read from a
     * file which is no longer open.
     */
    @Override
    public void close() throws IOException {
      next = null;
      if (!closed) {
        closed = true;
        reader.close();
      }
    }
  }

  /**
   * The basic and enhanced graph of each sentence of a file, one sentence at a time.
   *<br>
   * This is the pair of graphs CoNLLUDocumentWriter writes a sentence
   * from, and two things are done to match what it expects of them:
   *<br>
   * The comments are put on the graphs.  A sentence keeps them in its
   * CommentsAnnotation, but printSemanticGraph asks the basic graph for
   * them.
   *<br>
   * A sentence with no enhanced dependencies of its own is given the basic
   * graph as its enhanced graph rather than null, since the writer treats
   * a null enhanced graph as a reason to look for the dependencies on the
   * words instead, where they are not.
   */
  public GraphIterator graphIterator(String filePath) throws IOException {
    return new GraphIterator(filePath);
  }

  public class GraphIterator implements Iterator<Pair<SemanticGraph, SemanticGraph>>, Closeable {
    private final SentenceIterator sentences;

    private GraphIterator(String filePath) throws IOException {
      this.sentences = sentenceIterator(filePath);
    }

    @Override
    public boolean hasNext() {
      return sentences.hasNext();
    }

    @Override
    public Pair<SemanticGraph, SemanticGraph> next() {
      CoreMap sentence = sentences.next();
      SemanticGraph basic = sentence.get(SemanticGraphCoreAnnotations.BasicDependenciesAnnotation.class);
      SemanticGraph enhanced = sentence.get(SemanticGraphCoreAnnotations.EnhancedDependenciesAnnotation.class);
      if (enhanced == null) {
        enhanced = basic;
      }
      List<String> comments = sentence.get(CoreAnnotations.CommentsAnnotation.class);
      if (comments != null) {
        for (String comment : comments) {
          basic.addComment(comment);
          if (enhanced != basic) {
            enhanced.addComment(comment);
          }
        }
      }
      return new Pair<>(basic, enhanced);
    }

    @Override
    public void close() throws IOException {
      sentences.close();
    }
  }

  /**
   * Convert a CoNLLUDocument into an Annotation
   * The convention is that a CoNLLU document represents a list of sentences,
   * one sentence per line, separated by newline.
   **/
  public Annotation convertCoNLLUDocumentToAnnotation(CoNLLUDocument doc) {
    Annotation finalAnnotation = new Annotation("");
    // build sentences
    List<CoreMap> sentences = new ArrayList<>();
    for (CoNLLUSentence sent : doc.sentences) {
      // pass in the sentences.size() so we can build the CoreLabels with the correct sentIndex()
      // this way, we don't mess up the hashCodes later
      sentences.add(convertCoNLLUSentenceToCoreMap(doc, sent, sentences.size()));
    }
    // set sentences
    finalAnnotation.set(CoreAnnotations.SentencesAnnotation.class, sentences);
    // build document wide CoreLabels list
    // TODO: should we set document annotation?
    List<CoreLabel> tokens = new ArrayList<>();
    finalAnnotation.set(CoreAnnotations.TokensAnnotation.class, tokens);
    int documentIdx = 0;
    int sentenceIdx = 0;
    CoreLabel previousToken = null;
    for (CoreMap sentence : sentences) {
      documentIdx = attachDocumentAnnotations(sentence, sentenceIdx, documentIdx, previousToken, tokens);
      previousToken = lastToken(sentence);
      sentenceIdx++;
    }
    // make sure to set docText AFTER all the above processing
    // the doc.docText is derived from the sentences (not the comments)
    finalAnnotation.set(CoreAnnotations.TextAnnotation.class, doc.docText.toString());
    return finalAnnotation;
  }

  /**
   * Check that a line has the ten columns CoNLL-U gives every line.
   *<br>
   * A line is recognized as a token, an MWT or an empty word by how it
   * starts, so one which is cut short gets that far and then falls over on
   * whichever column is missing.  Saying which line it was, and which
   * sentence, is the difference between a fixable report and a puzzle.
   */
  static void checkColumnCount(String[] fields, CoNLLUSentence sentence, int lineNumber) {
    if (fields.length < CoNLLU_MiscField + 1) {
      // the columns are shown separated by a written out \t rather than by
      // the tabs themselves, since the point of the message is to show
      // where the columns of the line actually are
      throw new IllegalArgumentException("Cannot read a CoNLL-U line with " + fields.length +
                                         " columns, expected at least " + (CoNLLU_MiscField + 1) +
                                         ", " + describeLine(sentence, lineNumber) + ": |" +
                                         String.join("\\t", fields) + "|");
    }
  }

  /** Where a line came from, by its line number when there is one */
  static String describeLine(CoNLLUSentence sentence, int lineNumber) {
    String where = "in " + sentence.description();
    return lineNumber == UNKNOWN_LINE_NUMBER ? where : "on line " + lineNumber + ", " + where;
  }

  /**
   * Parse a bar separated misc field, such as SpaceAfter=No|Gloss=cat, into its key value pairs.
   *<br>
   * A LinkedHashMap, since the order of the keys is kept if the document
   * is written back out as CoNLL-U.  A piece with no = in it is skipped.
   * A value may itself contain =, and keeps it.
   */
  public static Map<String, String> parseKeyValues(String field) {
    Map<String, String> keyValues = new LinkedHashMap<>();
    if (field == null || field.equals("_")) {
      return keyValues;
    }
    int start = 0;
    while (start <= field.length()) {
      int end = field.indexOf('|', start);
      if (end < 0) {
        end = field.length();
      }
      int equals = field.indexOf('=', start);
      if (equals >= 0 && equals < end) {
        keyValues.put(field.substring(start, equals), field.substring(equals + 1, end));
      }
      start = end + 1;
    }
    return keyValues;
  }

  /**
   * Attach to a sentence what depends on where it sits in its document.
   *<br>
   * This is its index in the document, the text which carries over from
   * the sentence ahead of it, and the span of the document's tokens which
   * are its own.  A sentence read one at a time gets exactly the same
   * treatment as one read as part of a whole document, which is how the
   * two ways of reading a file end up agreeing.
   *
   * @param previousToken The last word of the sentence before this one, or null for the first
   * @param documentTokens Collects the words of the document in order, or null when they are not being collected
   * @return The document token index to give the sentence after this one
   */
  static int attachDocumentAnnotations(CoreMap sentence, int sentenceIdx, int documentTokenIdx,
                                       CoreLabel previousToken, List<CoreLabel> documentTokens) {
    sentence.set(CoreAnnotations.SentenceIndexAnnotation.class, sentenceIdx);
    List<CoreLabel> sentenceTokens = sentence.get(CoreAnnotations.TokensAnnotation.class);
    // the space between two sentences is written twice, as the after of
    // the last word of one and the before of the first word of the next
    if (previousToken != null && !sentenceTokens.isEmpty()) {
      sentenceTokens.get(0).set(CoreAnnotations.BeforeAnnotation.class,
                                previousToken.get(CoreAnnotations.AfterAnnotation.class));
    }
    for (CoreLabel token : sentenceTokens) {
      token.set(CoreAnnotations.TokenBeginAnnotation.class, documentTokenIdx);
      token.set(CoreAnnotations.TokenEndAnnotation.class, documentTokenIdx + 1);
      if (documentTokens != null) {
        documentTokens.add(token);
      }
      ++documentTokenIdx;
    }
    return documentTokenIdx;
  }

  /**
   * The last word of a sentence, or null if it has none
   *<br>
   * A sentence with no words hands nothing on to the sentence after it.
   * That is not legal CoNLL-U, but a file with stray comments in it can
   * still produce one.
   */
  private static CoreLabel lastToken(CoreMap sentence) {
    List<CoreLabel> sentenceTokens = sentence.get(CoreAnnotations.TokensAnnotation.class);
    return sentenceTokens.isEmpty() ? null : sentenceTokens.get(sentenceTokens.size() - 1);
  }

  public static final String rebuildMisc(Map<String, String> miscKeyValues) {
    if (miscKeyValues.size() == 0) {
      return null;
    }

    // rebuild the misc, since we have removed the SpaceAfter, SpacesAfter, and SpacesBefore
    StringBuilder misc = new StringBuilder();
    for (Map.Entry<String, String> entry : miscKeyValues.entrySet()) {
      if (misc.length() > 0) {
        misc.append("|");
      }
      misc.append(entry.getKey());
      misc.append("=");
      misc.append(entry.getValue());
    }
    return misc.toString();
  }

  /**
   * Convert a single ten column CoNLLU line into a CoreLabel
   */
  public CoreLabel convertLineToCoreLabel(CoNLLUSentence sentence, String line, int sentenceIdx) {
    return convertLineToCoreLabel(sentence, line.split("\t"), sentenceIdx, UNKNOWN_LINE_NUMBER);
  }

  /**
   * Convert the already split fields of a ten column CoNLLU line into a CoreLabel
   */
  public CoreLabel convertLineToCoreLabel(CoNLLUSentence sentence, String[] fields, int sentenceIdx) {
    return convertLineToCoreLabel(sentence, fields, sentenceIdx, UNKNOWN_LINE_NUMBER);
  }

  /**
   * Convert the fields of a CoNLLU line into a CoreLabel which knows which line it was
   */
  public CoreLabel convertLineToCoreLabel(CoNLLUSentence sentence, String[] fields, int sentenceIdx, int lineNumber) {
    checkColumnCount(fields, sentence, lineNumber);
    // a CoNLL-U token ends up with roughly twenty annotations, so the
    // CoreLabel is built wide enough to hold them without regrowing
    CoreLabel cl = new CoreLabel(24);
    cl.set(CoreAnnotations.SentenceIndexAnnotation.class, sentenceIdx);
    if (lineNumber != UNKNOWN_LINE_NUMBER) {
      cl.set(CoreAnnotations.LineNumberAnnotation.class, lineNumber);
    }

    String indexField = fields[CoNLLU_IndexField];
    int sentenceTokenIndex;
    boolean isEmpty;
    if (indexField.indexOf('.') >= 0) {
      isEmpty = true;
      String[] indexPieces = indexField.split("[.]", 2);
      sentenceTokenIndex = Integer.valueOf(indexPieces[0]);
      cl.setIndex(sentenceTokenIndex);
      int emptyIndex = Integer.valueOf(indexPieces[1]);
      cl.set(CoreAnnotations.EmptyIndexAnnotation.class, emptyIndex);
    } else {
      isEmpty = false;
      sentenceTokenIndex = Integer.valueOf(indexField);
      cl.setIndex(sentenceTokenIndex);
    }

    cl.setWord(fields[CoNLLU_WordField]);
    cl.setValue(fields[CoNLLU_WordField]);
    cl.setOriginalText(fields[CoNLLU_WordField]);
    cl.setIsNewline(false);

    if (!fields[CoNLLU_LemmaField].equals("_"))
      cl.setLemma(fields[CoNLLU_LemmaField]);

    if (!fields[CoNLLU_UPOSField].equals("_"))
      cl.set(CoreAnnotations.CoarseTagAnnotation.class, fields[CoNLLU_UPOSField]);

    final String xpos = fields[CoNLLU_XPOSField];
    if (!xpos.equals("_"))
      cl.setTag(xpos);

    if (!fields[CoNLLU_FeaturesField].equals("_")) {
      CoNLLUFeatures features = new CoNLLUFeatures(fields[CoNLLU_FeaturesField]);
      cl.set(CoreAnnotations.CoNLLUFeats.class, features);
    }
    for (int extraColumnIdx = 10; extraColumnIdx < columnCount && extraColumnIdx < fields.length;
         extraColumnIdx++) {
      cl.set(extraColumns.get(extraColumnIdx), fields[extraColumnIdx]);
    }

    // LinkedHashMap because we care about trying to preserve the order of the keys
    // for later if we output the document in conllu
    // (although this doesn't put SpaceAfter in a canonical order)
    Map<String, String> miscKeyValues = parseKeyValues(fields[CoNLLU_MiscField]);

    // SpacesBefore on a word that isn't the first in a document will
    // be replaced with the SpacesAfter from the previous token later
    String spacesBefore = miscKeyValues.get("SpacesBefore");
    if (spacesBefore != null) {
      cl.setBefore(unescapeSpacesAfter(spacesBefore));
      miscKeyValues.remove("SpacesBefore");
    }

    // handle the MWT info and after text
    if (isEmpty) {
      // don't set an after for empty tokens
      // empty tokens are not considered part of MWT
      cl.setIsMWT(false);
      cl.setIsMWTFirst(false);
    } else if (sentence.mwtData.containsKey(sentenceTokenIndex - 1)) {
      String miscInfo = sentence.mwtMiscs.get(sentence.mwtData.get(sentenceTokenIndex - 1));
      Map<String, String> mwtKeyValues = parseKeyValues(miscInfo);

      // set MWT text
      cl.set(CoreAnnotations.MWTTokenTextAnnotation.class,
             sentence.mwtTokens.get(sentence.mwtData.get(sentenceTokenIndex - 1)));
      cl.setIsMWT(true);
      // check if first
      if (sentence.mwtData.containsKey(sentenceTokenIndex - 2) &&
          sentence.mwtData.get(sentenceTokenIndex-2).equals(sentence.mwtData.get(sentenceTokenIndex-1))) {
        cl.setIsMWTFirst(false);
      } else {
        cl.setIsMWTFirst(true);

        // if we are first, look for SpacesBefore
        String mwtSpacesBefore = mwtKeyValues.get("SpacesBefore");
        if (mwtSpacesBefore != null) {
          cl.setBefore(unescapeSpacesAfter(mwtSpacesBefore));
        }
      }
      // SpaceAfter / SpacesAfter should only apply to the last word in an MWT
      // all other words are treated as implicitly having SpaceAfter=No
      if (sentence.mwtData.containsKey(sentenceTokenIndex) &&
          sentence.mwtData.get(sentenceTokenIndex).equals(sentence.mwtData.get(sentenceTokenIndex-1))) {
        // is there a next word MWT?
        // and it's the same MWT as this word?
        // then we aren't last, and SpaceAfter="" is implicitly true
        cl.setAfter("");
      } else {
        String spaceAfter = miscToSpaceAfter(mwtKeyValues);
        cl.setAfter(spaceAfter);
      }
      if (cl.isMWTFirst()) {
        mwtKeyValues.remove("SpaceAfter");
        mwtKeyValues.remove("SpacesAfter");
        mwtKeyValues.remove("SpacesBefore");

        String mwtMisc = rebuildMisc(mwtKeyValues);
        if (mwtMisc != null) {
          cl.set(CoreAnnotations.MWTTokenMiscAnnotation.class, mwtMisc);
        }

        // UD only allows Typo=Yes here, but any features are kept
        // so that the token round trips if that ever changes
        String mwtFeats = sentence.mwtFeats.get(sentence.mwtData.get(sentenceTokenIndex - 1));
        if (!mwtFeats.equals("_")) {
          cl.set(CoreAnnotations.MWTTokenFeatsAnnotation.class, new CoNLLUFeatures(mwtFeats));
        }
      }
    } else {
      cl.setIsMWT(false);
      cl.setIsMWTFirst(false);

      String spaceAfter = miscToSpaceAfter(miscKeyValues);
      cl.setAfter(spaceAfter);
    }
    miscKeyValues.remove("SpaceAfter");
    miscKeyValues.remove("SpacesAfter");
    String misc = rebuildMisc(miscKeyValues);
    if (misc != null) {
      cl.set(CoreAnnotations.CoNLLUMisc.class, misc);
    }
    return cl;
  }

  /**
   * Convert a list of CoNLL-U token lines into a sentence CoreMap
   **/
  public CoreMap convertCoNLLUSentenceToCoreMap(CoNLLUDocument doc, CoNLLUSentence sentence, int sentenceIdx) {
    List<String> lines = sentence.tokenLines;
    // each line is split once here, and the fields are then reused for the
    // CoreLabel and for the basic and enhanced graphs
    List<String[]> tokenFields = new ArrayList<>(lines.size());
    for (String line : lines) {
      tokenFields.add(line.split("\t"));
    }
    // create CoreLabels
    List<CoreLabel> coreLabels = new ArrayList<CoreLabel>(tokenFields.size());
    for (int i = 0; i < tokenFields.size(); i++) {
      CoreLabel cl = convertLineToCoreLabel(sentence, tokenFields.get(i), sentenceIdx,
                                            sentence.tokenLineNumbers.get(i));
      coreLabels.add(cl);
    }
    for (int i = 1 ; i < coreLabels.size() ; i++) {
      // all words should match the after of the previous token
      coreLabels.get(i).set(CoreAnnotations.BeforeAnnotation.class,
                            coreLabels.get(i - 1).get(CoreAnnotations.AfterAnnotation.class));
    }
    // handle MWT tokens and build the final sentence text
    int sentenceCharBegin = doc.docText.length();
    int processedMWTTokens = 0;
    // for MWT created CoreLabels set all of them to the character offsets of the MWT
    int lastMWTCharBegin = -1;
    int lastMWTCharEnd = -1;
    for (CoreLabel cl : coreLabels) {
      // check if this CoreLabel was derived from an MWT
      if (sentence.mwtData.containsKey(cl.index() - 1)) {
        if (sentence.mwtData.get(cl.index() - 1) == processedMWTTokens) {
          // add this MWT to the doc text
          cl.setBeginPosition(doc.docText.length());
          doc.docText.append(sentence.mwtTokens.get(processedMWTTokens));
          cl.setEndPosition(doc.docText.length());
          lastMWTCharBegin = cl.beginPosition();
          lastMWTCharEnd = cl.endPosition();
          // add after for this MWT by getting after of last CoreLabel for this MWT
          doc.docText.append(coreLabels.get(sentence.mwtLastCoreLabels.get(processedMWTTokens)).after());
          // move on to next MWT
          processedMWTTokens += 1;
        } else {
          cl.setBeginPosition(lastMWTCharBegin);
          cl.setEndPosition(lastMWTCharEnd);
        }
        cl.setIsMWT(true);
      } else {
        cl.setBeginPosition(doc.docText.length());
        doc.docText.append(cl.word());
        cl.setEndPosition(doc.docText.length());
        doc.docText.append(cl.after());
      }
    }

    List<String[]> emptyFields = new ArrayList<>(sentence.emptyLines.size());
    for (String line : sentence.emptyLines) {
      emptyFields.add(line.split("\t"));
    }
    List<CoreLabel> emptyLabels = new ArrayList<CoreLabel>(emptyFields.size());
    for (int i = 0; i < emptyFields.size(); i++) {
      CoreLabel cl = convertLineToCoreLabel(sentence, emptyFields.get(i), sentenceIdx,
                                            sentence.emptyLineNumbers.get(i));
      emptyLabels.add(cl);
    }

    // build sentence CoreMap with full text
    Annotation sentenceCoreMap = new Annotation(doc.docText.substring(sentenceCharBegin).trim());
    // add tokens
    sentenceCoreMap.set(CoreAnnotations.TokensAnnotation.class, coreLabels);
    // add empty tokens, if any exist
    if (emptyLabels.size() > 0) {
      sentenceCoreMap.set(CoreAnnotations.EmptyTokensAnnotation.class, emptyLabels);
    }

    // to build the basic SemanticGraph, first, prebuild the
    // IndexedWords that will make up the basic graph
    // (and possibly the enhanced graph)
    Map<String, IndexedWord> graphNodes = new HashMap<>(coreLabels.size() + emptyLabels.size());
    for (CoreLabel label : coreLabels) {
      String index = Integer.toString(label.index());
      graphNodes.put(index, new IndexedWord(label));
    }
    for (CoreLabel empty : emptyLabels) {
      String index = empty.index() + "." + empty.get(CoreAnnotations.EmptyIndexAnnotation.class);
      graphNodes.put(index, new IndexedWord(empty));
    }

    boolean hasEnhanced = false;
    // build SemanticGraphEdges for a basic graph
    List<SemanticGraphEdge> graphEdges = new ArrayList<>();
    List<IndexedWord> graphRoots = new ArrayList<>();
    for (String[] fields : tokenFields) {
      // track whether any of these lines signify there is an enhanced graph
      hasEnhanced = hasEnhanced || !fields[CoNLLU_EnhancedField].equals("_");
      IndexedWord dependent = graphNodes.get(fields[CoNLLU_IndexField]);
      if (fields[CoNLLU_GovField].equals("0")) {
        // no edges for the ROOT node
        graphRoots.add(dependent);
      } else {
        IndexedWord gov = graphNodes.get(fields[CoNLLU_GovField]);
        if (gov == null) {
          throw new IllegalArgumentException("Word " + fields[CoNLLU_IndexField] + " of " +
                                             sentence.description() + " has the head " +
                                             fields[CoNLLU_GovField] +
                                             ", which is not a word of this sentence");
        }
        GrammaticalRelation reln = GrammaticalRelation.valueOf(Language.UniversalEnglish, fields[CoNLLU_RelnField]);
        graphEdges.add(new SemanticGraphEdge(gov, dependent, reln, 1.0, false));
      }
    }
    // build SemanticGraph
    SemanticGraph depParse = SemanticGraphFactory.makeFromEdges(graphEdges, graphRoots);
    // add dependency graph
    sentenceCoreMap.set(SemanticGraphCoreAnnotations.BasicDependenciesAnnotation.class, depParse);

    if (hasEnhanced) {
      List<SemanticGraphEdge> enhancedEdges = new ArrayList<>();
      List<IndexedWord> enhancedRoots = new ArrayList<>();

      List<String[]> allFields = new ArrayList<>(tokenFields.size() + emptyFields.size());
      allFields.addAll(tokenFields);
      allFields.addAll(emptyFields);
      for (String[] fields : allFields) {
        String enhancedField = fields[CoNLLU_EnhancedField];
        // a word can have no enhanced dependencies of its own while other
        // words in the same sentence do.  it simply gets no incoming edge
        if (enhancedField.equals("_")) {
          continue;
        }
        IndexedWord dependent = graphNodes.get(fields[CoNLLU_IndexField]);
        String[] arcs = enhancedField.split("[|]");
        for (String arc : arcs) {
          String[] arcPieces = arc.split(":", 2);
          if (arcPieces[0].equals("0")) {
            enhancedRoots.add(dependent);
          } else {
            if (arcPieces.length < 2) {
              throw new IllegalArgumentException("Cannot parse the enhanced dependency |" + arc +
                                                 "| of word " + fields[CoNLLU_IndexField] + " of " +
                                                 sentence.description() +
                                                 ": expected a head and a relation separated by :");
            }
            IndexedWord gov = graphNodes.get(arcPieces[0]);
            if (gov == null) {
              throw new IllegalArgumentException("The enhanced dependency |" + arc + "| of word " +
                                                 fields[CoNLLU_IndexField] + " of " +
                                                 sentence.description() + " has the head " +
                                                 arcPieces[0] + ", which is not a word of this sentence");
            }
            GrammaticalRelation reln = GrammaticalRelation.valueOf(Language.UniversalEnglish, arcPieces[1]);
            enhancedEdges.add(new SemanticGraphEdge(gov, dependent, reln, 1.0, false));
          }
        }
      }
      SemanticGraph enhancedParse = SemanticGraphFactory.makeFromEdges(enhancedEdges, enhancedRoots);
      sentenceCoreMap.set(SemanticGraphCoreAnnotations.EnhancedDependenciesAnnotation.class, enhancedParse);
    }

    sentenceCoreMap.set(CoreAnnotations.CommentsAnnotation.class, sentence.comments);
    return sentenceCoreMap;
  }

}
