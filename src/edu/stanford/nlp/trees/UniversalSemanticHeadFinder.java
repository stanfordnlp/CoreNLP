package edu.stanford.nlp.trees; 

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import edu.stanford.nlp.ling.HasCategory;
import edu.stanford.nlp.ling.HasTag;
import edu.stanford.nlp.ling.HasWord;
import edu.stanford.nlp.ling.Label;
import edu.stanford.nlp.trees.tregex.TregexMatcher;
import edu.stanford.nlp.trees.tregex.TregexPattern;
import edu.stanford.nlp.util.ArrayUtils;
import edu.stanford.nlp.util.Generics;
import edu.stanford.nlp.util.logging.Redwood;


/**
 * Implements a 'semantic head' variant of the the HeadFinder found
 * in Michael Collins' 1999 thesis.
 * This version chooses the semantic head verb rather than the verb form
 * for cases with verbs.  And it makes similar themed changes to other
 * categories: e.g., in question phrases, like "Which Brazilian game", the
 * head is made "game" not "Which" as in common PTB head rules.
 * <p>
 * By default the SemanticHeadFinder uses a treatment of copula where the
 * complement of the copula is taken as the head.  That is, a sentence like
 * "Bill is big" will be analyzed as:
 * <p>
 * {@code nsubj}(big, Bill) <br>
 * {@code cop}(big, is)
 * <p>
 * This analysis is used for questions and declaratives for adjective
 * complements and declarative nominal complements.  However Wh-sentences
 * with nominal complements do not receive this treatment.
 * "Who is the president?" is analyzed with "the president" as nsubj and "who"
 * as "attr" of the copula:
 * <p>
 * {@code nsubj}(is, president)<br>
 * {@code attr}(is, Who)
 * <p>
 * (Such nominal copula sentences are complex: arguably, depending on the
 * circumstances, several analyses are possible, with either the overt NP able
 * to be any of the subject, the predicate, or one of two referential entities
 * connected by an equational copula.  These uses aren't differentiated.)
 * <p>
 * Existential sentences are treated as follows:
 * <p>
 * "There is a man" <br>
 * {@code expl}(is, There) <br>
 * {@code det}(man-4, a-3) <br>
 * {@code nsubj}(is-2, man-4)<br>
 *
 * @author John Rappaport
 * @author Marie-Catherine de Marneffe
 * @author Anna Rafferty
 * @author Sebastian Schuster
 */
public class UniversalSemanticHeadFinder extends ModCollinsHeadFinder  {

  /** A logger for this class */
  private static Redwood.RedwoodChannels log = Redwood.channels(UniversalSemanticHeadFinder.class);

  private static final boolean DEBUG = System.getProperty("SemanticHeadFinder", null) != null;

  /* A few times the apostrophe is missing on "'s", so we have "s" */
  /* Tricky auxiliaries: "a", "na" is from "(gon|wan)na", "ve" from "Weve", etc.  "of" as non-standard for "have" */
  /* "as" is "has" with missing first letter. "to" is rendered "the" once in EWT. */
  private static final String[] auxiliaries = {
          "will", "wo", "shall", "sha", "may", "might", "should", "would", "can", "could", "ca", "must", "'ll", "ll", "-ll", "cold",
          "has", "have", "had", "having", "'ve", "ve", "v", "of", "hav", "hvae", "as",
          "get", "gets", "getting", "got", "gotten", "do", "does", "did", "'d", "d", "du",
          "to", "2", "na", "a", "ot", "ta", "the", "too" };

  // include Charniak tags (AUX, AUXG) so can do BLLIP right
  private static final String[] verbTags = {"TO", "MD", "VB", "VBD", "VBP", "VBZ", "VBG", "VBN", "AUX", "AUXG"};
  // These ones are always auxiliaries, even if the word is "too", "my", or whatever else appears in web text.
  private static final String[] unambiguousAuxTags = {"TO", "MD", "AUX", "AUXG"};


  private final Set<String> verbalAuxiliaries;
  private final Set<String> copulars;
  private final Set<String> passiveAuxiliaries;
  private final Set<String> verbalTags;
  private final Set<String> unambiguousAuxiliaryTags;

  private final boolean makeCopulaHead;


  public UniversalSemanticHeadFinder() {
    this(new PennTreebankLanguagePack(), true);
  }

  public UniversalSemanticHeadFinder(boolean noCopulaHead) {
    this(new PennTreebankLanguagePack(), noCopulaHead);
  }


  /** Create a SemanticHeadFinder.
   *
   * @param tlp The TreebankLanguagePack, used by the superclass to get basic
   *     category of constituents.
   * @param noCopulaHead If true, a copular verb (a form of be)
   *     is not treated as head when it has an AdjP or NP complement.  If false,
   *     a copula verb is still always treated as a head.  But it will still
   *     be treated as an auxiliary in periphrastic tenses with a VP complement.
   */
  public UniversalSemanticHeadFinder(TreebankLanguagePack tlp, boolean noCopulaHead) {
    super(tlp);

    // TODO: reverse the polarity of noCopulaHead
    this.makeCopulaHead = !noCopulaHead;

    ruleChanges();

    // make a distinction between auxiliaries and copula verbs to
    // get the NP has semantic head in sentences like "Bill is an honest man".  (Added "sha" for "shan't" May 2009
    verbalAuxiliaries = Generics.newHashSet(Arrays.asList(auxiliaries));

    passiveAuxiliaries = Generics.newHashSet(Arrays.asList(EnglishPatterns.beGetVerbs));

    //copula verbs having an NP complement
    copulars = Generics.newHashSet();
    if (noCopulaHead) {
      copulars.addAll(Arrays.asList(EnglishPatterns.copularVerbs));
    }

    verbalTags = Generics.newHashSet(Arrays.asList(verbTags));
    unambiguousAuxiliaryTags = Generics.newHashSet(Arrays.asList(unambiguousAuxTags));
  }

  @Override
  public boolean makesCopulaHead() {
    return makeCopulaHead;
  }

  //makes modifications of Collins' rules to better fit with semantic notions of heads
  private void ruleChanges() {
    //  NP: don't want a POS to be the head
    nonTerminalInfo.put("NP", new String[][]{{"rightdis", "NN", "NNP", "NNPS", "NNS", "$", "NX", "NML", "JJR", "WP"}, {"left", "NP", "PRP"}, {"rightdis", "ADJP", "FW", "CD", "JJ", "QP"}, {"rightdis", "JJS", "DT", "WDT", "NML", "PRN", "RB", "RBR", "ADVP"}, {"left", "POS"}});
    nonTerminalInfo.put("NX", nonTerminalInfo.get("NP"));
    nonTerminalInfo.put("NML", nonTerminalInfo.get("NP"));
    // WHNP clauses should have the same sort of head as an NP
    // but it a WHNP has a NP and a WHNP under it, the WHNP should be the head.  E.g.,  (WHNP (WHNP (WP$ whose) (JJ chief) (JJ executive) (NN officer))(, ,) (NP (NNP James) (NNP Gatward))(, ,))
    nonTerminalInfo.put("WHNP", new String[][]{{"rightdis", "NN", "NNP", "NNPS", "NNS", "NX", "NML", "JJR", "WP"}, {"left", "WHNP", "NP"}, {"rightdis", "$", "ADJP", "PRN", "FW"}, {"right", "CD"}, {"rightdis", "JJ", "JJS", "RB", "QP"}, {"left", "WHPP", "WHADJP", "WP$", "WDT"}});
    //WHADJP
    nonTerminalInfo.put("WHADJP", new String[][]{{"left", "ADJP", "JJ", "JJR", "WP"}, {"right", "RB"}, {"right"}});
    //WHADJP
    nonTerminalInfo.put("WHADVP", new String[][]{{"rightdis", "WRB", "WHADVP", "RB", "JJ"}}); // if not WRB or WHADVP, probably has flat NP structure, allow JJ for "how long" constructions
    // QP: we don't want the first CD to be the semantic head (e.g., "three billion": head should be "billion"), so we go from right to left
    nonTerminalInfo.put("QP", new String[][]{{"right", "$", "NNS", "NN", "CD", "JJ", "PDT", "DT", "IN", "RB", "NCD", "QP", "JJR", "JJS"}});

    // S, SBAR and SQ clauses should prefer the main verb as the head
    // S: "He considered him a friend" -> we want a friend to be the head
    nonTerminalInfo.put("S", new String[][]{{"left", "VP", "S", "FRAG", "SBAR", "ADJP", "UCP", "TO"}, {"right", "NP"}});

    nonTerminalInfo.put("SBAR", new String[][]{{"left", "S", "SQ", "SINV", "SBAR", "FRAG", "VP", "WHNP", "WHPP", "WHADVP", "WHADJP", "IN", "DT"}});
    // VP shouldn't be needed in SBAR, but occurs in one buggy tree in PTB3 wsj_1457 and otherwise does no harm

    if (makeCopulaHead) {
      nonTerminalInfo.put("SQ", new String[][]{{"left", "VP", "SQ", "VB", "VBZ", "VBD", "VBP", "MD", "AUX", "AUXG", "ADJP"}});
    } else {
      nonTerminalInfo.put("SQ", new String[][]{{"left", "VP", "SQ", "ADJP", "VB", "VBZ", "VBD", "VBP", "MD", "AUX", "AUXG"}});
    }

    // UCP take the first element as head
    nonTerminalInfo.put("UCP", new String[][]{{"left"}});

    // CONJP: We generally want the rightmost particle or the leftmost conjunction as head
    // JJ is for weird tagging of "not only" in PTB
    nonTerminalInfo.put("CONJP", new String[][]{{"right", "JJ", "RB"}, {"left", "CC", "IN"}, {"right", "VB"}});

    // FRAG: crap rule needs to be change if you want to parse
    // glosses; but it is correct to have ADJP and ADVP before S
    // because of weird parses of reduced sentences.
    nonTerminalInfo.put("FRAG", new String[][]{{"left", "IN"}, {"right", "RB"}, {"left", "NP"}, {"left", "ADJP", "ADVP", "FRAG", "S", "SBAR", "VP"}});

    // PRN: sentence first
    nonTerminalInfo.put("PRN", new String[][]{{"left", "VP", "SQ", "S", "SINV", "SBAR", "NP", "ADJP", "PP", "ADVP", "INTJ", "WHNP", "NAC", "VBP", "JJ", "NN", "NNP"}});

    // add the constituent XS (special node to add a layer in a QP tree introduced in our QPTreeTransformer)
    nonTerminalInfo.put("XS", new String[][]{{"right", "IN"}});
    // XSL is similar to XS, but is specifically for left headed phrases
    nonTerminalInfo.put("XSL", new String[][]{{"left"}});

    // add a rule to deal with the CoNLL data
    nonTerminalInfo.put("EMBED", new String[][]{{"right", "INTJ"}});

    // USD: NP is head of PP
    nonTerminalInfo.put("PP", new String[][]{{"left", "NP", "S", "SBAR", "SBARQ", "ADVP", "PP", "VP", "ADJP", "FRAG", "UCP", "PRN"}, {"right"}});

    nonTerminalInfo.put("WHPP", nonTerminalInfo.get("PP"));

    // Special constituent for multi-word expressions
    nonTerminalInfo.put("MWE", new String[][]{{"left"}});
    nonTerminalInfo.put("FLAT", new String[][]{{"left"}});

    nonTerminalInfo.put("PCONJP", new String[][]{{"left"}});

    nonTerminalInfo.put("ADJP", new String[][]{{"left", "$"}, {"rightdis", "NNS", "NN", "NNP", "JJ", "QP", "VBN", "VBG"}, {"left", "ADJP"}, {"rightdis", "JJP", "JJR", "JJS", "DT", "RB", "RBR", "CD", "IN", "VBD"}, {"left", "ADVP", "NP"}});

    nonTerminalInfo.put("INTJ", new String[][]{{"rightdis", "NNS", "NN", "NNP"}, {"left"}});

    nonTerminalInfo.put("ADVP", new String[][]{{"left", "ADVP"},
        {"rightdis", "RB", "RBR", "RBS", "JJ", "JJR", "JJS"},
        {"rightdis", "RP", "DT", "NN", "CD", "NP", "VBN", "NNP", "CC", "FW", "NNS", "ADJP", "NML"}, {"left"}});

    nonTerminalInfo.put("GAPPINGP", new String[][]{{"left", "NP", "NX", "WHNP", "ADJP", "PP", "S", "SBAR", "SBARQ", "SINV", "SQ", "ADVP"}, {"left"},
            {"rightdis", "RB", "RBR", "RBS", "JJ", "JJR", "JJS"},
            {"rightdis", "RP", "DT", "NN", "CD", "NP", "VBN", "NNP", "CC", "FW", "NNS", "ADJP", "NML"}, {"left"}});


  }


  private boolean shouldSkip(Tree t, boolean origWasInterjection) {
    return t.isPreTerminal() && (tlp.isPunctuationTag(t.value()) || ! origWasInterjection && "UH".equals(t.value())) ||
           "INTJ".equals(t.value()) && ! origWasInterjection;
  }

  private int findPreviousHead(int headIdx, Tree[] daughterTrees, boolean origWasInterjection) {
    boolean seenSeparator = false;
    int newHeadIdx = headIdx;
    while (newHeadIdx >= 0) {
      newHeadIdx = newHeadIdx - 1;
      if (newHeadIdx < 0) {
        return newHeadIdx;
      }
      String label = tlp.basicCategory(daughterTrees[newHeadIdx].value());
      if (",".equals(label) || ":".equals(label)) {
        seenSeparator = true;
      } else if (daughterTrees[newHeadIdx].isPreTerminal() && (tlp.isPunctuationTag(label) || ! origWasInterjection && "UH".equals(label)) ||
               "INTJ".equals(label) && ! origWasInterjection) {
        // keep looping
      } else {
        if ( ! seenSeparator) {
          newHeadIdx = -1;
        }
        break;
      }
    }
    return newHeadIdx;
  }

  private static final Pattern ETC_WORD = Pattern.compile("(?i)etc|ect");

  /**
   * True if everything after headIdx is punctuation, including a comma,
   * and a single "etc", as in "clouds, beaches, deserts, etc"
   */
  private boolean followedByEtc(int headIdx, Tree[] daughterTrees) {
    boolean seenComma = false;
    boolean seenEtc = false;
    for (int i = headIdx + 1; i < daughterTrees.length; ++i) {
      Tree kid = daughterTrees[i];
      String label = tlp.basicCategory(kid.value());
      if (!seenEtc && ",".equals(label)) {
        seenComma = true;
      } else if (!seenEtc && seenComma && label.equals("FW") && kid.isPreTerminal() &&
                 ETC_WORD.matcher(kid.firstChild().value()).matches()) {
        seenEtc = true;
      } else if (!(kid.isPreTerminal() && tlp.isPunctuationTag(label))) {
        return false;
      }
    }
    return seenEtc;
  }

  /**
   * Overwrite the postOperationFix method.  For "a, b and c" or similar: we want "a" to be the head.
   * A list ending in "etc" with no conjunction, as in "a, b, c, etc", is treated the same way.
   */
  @Override
  protected int postOperationFix(int headIdx, Tree[] daughterTrees) {
    if (headIdx >= 2 && followedByEtc(headIdx, daughterTrees)) {
      int newHeadIdx = headIdx;
      while (newHeadIdx >= 2) {
        int nextHead = findPreviousHead(newHeadIdx, daughterTrees, false);
        if (nextHead < 0) {
          break;
        }
        newHeadIdx = nextHead;
      }
      return newHeadIdx;
    }
    if (headIdx >= 2) {
      String prevLab = tlp.basicCategory(daughterTrees[headIdx - 1].value());
      if (prevLab.equals("CC") || prevLab.equals("CONJP")) {
        boolean origWasInterjection = "UH".equals(tlp.basicCategory(daughterTrees[headIdx].value()));
        int newHeadIdx = headIdx - 2;
        // newHeadIdx is now left of conjunction.  Now try going back over commas, etc. for 3+ conjuncts
        // Don't allow INTJ unless conjoined with INTJ - important in informal genres "Oh and don't forget to call!"
        while (newHeadIdx >= 0 && shouldSkip(daughterTrees[newHeadIdx], origWasInterjection)) {
          newHeadIdx--;
        }
        // We're now at newHeadIdx < 0 or have found a left head
        // Now consider going back some number of punct that includes a , or : tagged thing and then find non-punct
        while (newHeadIdx >= 2) {
          int nextHead = findPreviousHead(newHeadIdx, daughterTrees, origWasInterjection);
          if (nextHead < 0) {
            break;
          }
          newHeadIdx = nextHead;
        }
        if (newHeadIdx >= 0) {
          headIdx = newHeadIdx;
        }
      }
    }
    return headIdx;
  }

  // Note: The first two SBARQ patterns only work when the SQ
  // structure has already been removed in CoordinationTransformer.
  static final TregexPattern[] headOfCopulaTregex = {
    // Matches phrases such as "what is wrong"
    TregexPattern.compile("SBARQ < (WHNP $++ (/^VB/ < " + EnglishPatterns.copularWordRegex + " $++ ADJP=head))"),

    // matches WHNP $+ VB<copula $+ NP
    // for example, "Who am I to judge?"
    // !$++ ADJP matches against "Why is the dog pink?"
    TregexPattern.compile("SBARQ < (WHNP=head $++ (/^VB/ < " + EnglishPatterns.copularWordRegex + " $+ NP !$++ ADJP))"),

    // the fronted adjective predicate in "How old is your cousin?"
    TregexPattern.compile("SBARQ < (WHADJP=head $++ (/^VB/ < " + EnglishPatterns.copularWordRegex + " $+ NP !$++ ADJP|VP))"),

    // Actually somewhat limited in scope, this detects "Tuesday it is",
    // "Such a great idea this was", etc
    TregexPattern.compile("SINV < (NP=head $++ (NP $++ (VP < (/^(?:VB|AUX)/ < " + EnglishPatterns.copularWordRegex + "))))"),
  };

  static final TregexPattern[] headOfConjpTregex = {
    TregexPattern.compile("CONJP < (CC <: /^(?i:but|and)$/ $+ (RB=head <: /^(?i:not)$/))"),
    TregexPattern.compile("CONJP < (CC <: /^(?i:but)$/ [ ($+ (RB=head <: /^(?i:also|rather)$/)) | ($+ (ADVP=head <: (RB <: /^(?i:also|rather)$/))) ])"),
    TregexPattern.compile("CONJP < (CC <: /^(?i:and)$/ [ ($+ (RB=head <: /^(?i:yet)$/)) | ($+ (ADVP=head <: (RB <: /^(?i:yet)$/))) ])"),
  };

  static final TregexPattern noVerbOverTempTregex = TregexPattern.compile("/^VP/ < NP-TMP !< /^V/ !< NNP|NN|NNPS|NNS|NP|JJ|ADJP|S");

  /**
   * Adverbs of place and direction which can be the predicate of a
   * copula, as in "he is here" or "the game is over", and wh-adverbs
   * moved back after a copula, as in "I know where he is".  Other adverbs
   * after a copula, as in "the goal is simply to win", are modifiers.
   * "ago" is left out, since "it was a year ago" is most often an
   * ellipsis, as in "higher than it was a year ago".
   */
  static final String COPULAR_ADVERB_REGEX = "/^(?i:here|there|everywhere|anywhere|somewhere|nowhere|elsewhere|" +
    "above|below|ahead|behind|around|away|back|close|near|nearby|down|up|uphill|downhill|upstairs|downstairs|" +
    "in|inside|indoors|out|outside|outdoors|off|on|over|through|together|home|abroad|overseas|aboard|along|apart|aside|" +
    "east|west|north|south|forward|far|farther|further|underway|" +
    "where|how|when|why|wherever|whenever)$/";

  /**
   * A predicate adverb followed by a measure phrase or a degree adverb,
   * as in "the Dow was down 80.53 points", "was off three pence" or
   * "earnings were down slightly", is the head of its ADVP, with the
   * measure phrase as obl:npmod and the degree adverb as advmod.  "far"
   * before another adverb is itself a degree adverb, as in "far short"
   * or "far more", and other adverbs after the first one are left to the
   * usual head rule, as in "came back early" or "read it out loud".
   */
  private static final String DEGREE_ADVERB_REGEX = "/^(?i:slightly|sharply|substantially|significantly|considerably|markedly|" +
    "modestly|marginally|fractionally|dramatically|steeply|strongly|moderately|somewhat|appreciably|noticeably|further)$/";

  static final TregexPattern headOfADVPTregex =
    TregexPattern.compile("ADVP <, (/^(?:RB|IN|RP)/=head < " + COPULAR_ADVERB_REGEX + " [ $+ (/^(?:NP|QP)/ [ << CD | << /^(?i:little|bit|lot)$/ ]) | $+ CD | !< /^(?i:far|farther|further)$/ $+ (/^RBR?$/ < " + DEGREE_ADVERB_REGEX + ") ])");

  /**
   * A measure before a preposition and its object, as in "two days
   * after the election", "four years in the making" or "two days after
   * leaving office", which PTB brackets as
   * (PP (NP two days) (IN after) (NP the election)).  The object is the
   * head, with the measure as its npmod, as in EWT.  A percentage keeps
   * the head, as in "22 % below regular prices", which
   * CoordinationTransformer rebrackets.
   */
  static final TregexPattern headOfMeasureBeforePrepTregex =
    TregexPattern.compile("@PP <1 (@NP " + CoordinationTransformer.MEASURE_BEFORE_PREP_CONDITION + ") <3 @NP|S=head !<4 __");

  /**
   * An inverted "here's the link" or "there was the problem": the
   * adverb before a VP which is just the copula is the predicate
   */
  static final TregexPattern headOfInvertedCopulaTregex =
    TregexPattern.compile("SINV < (/^(?:ADVP|PRT)/=head < (/^(?:RB|RP|IN|NN|JJ)/ < " + COPULAR_ADVERB_REGEX + ") $++ (VP < (/^(?:VB|AUX)/ < " + EnglishPatterns.copularWordRegex + ") !< /^(?:VP|ADJP|NP|UCP|PP|ADVP|PRT|S|SBAR)/))");

  /** An ADVP or PRT which is the predicate of a copula with no other predicate */
  static final TregexPattern copularAdverbTregex =
    TregexPattern.compile("/^(?:ADVP|PRT)/ < (/^(?:RB|RP|IN|NN|JJ|WRB)/ < " + COPULAR_ADVERB_REGEX + ")");

  /**
   * A clause which can be the predicate of a copula with no other
   * predicate, as in "Our goal is to provide tools", "The problem is
   * that customers leave", "The question is whether it works", "The
   * reason is because they are nice" or "The main reason is Google is
   * cheaper".  The clause is the head, with the copula as cop and the
   * subject as nsubj:outer, as in EWT and GUM.  An infinitive of "be"
   * or a perfect "to have", as in "is to be administered", "was not to
   * be", or "was to have been flown", is the modal "be to", which keeps
   * the copula as the head, as EWT mostly does for these.  An embedded
   * question with "how" or "why" is also a clause predicate here, as in
   * "A key question is how they acquired the strain".  After a pronoun
   * subject, as in "That's why I'm here", {@code CoordinationTransformer}
   * has already made it a free relative, as it has for "what", "when",
   * and other wh-words after any subject.
   *
   * @param name The name to give the clause in the tregex pattern
   * @return A tregex node description of the clause
   */
  public static String clausalPredicate(String name) {
    return "/^(?:S|SBAR)(?:-.*)?$/=" + name + " [ == (@S < (VP <, TO !< (VP <, (/^VB/ < /^(?i:be)$/)) !< (VP <, (/^VB/ < /^(?i:have)$/) < (VP <, VBN)))) | " +
      "== (@S < (NP $++ VP)) | == (@SBAR <, (IN < /^(?i:that|whether|if|because|for)$/)) | == (@SBAR <: (@S < (NP $++ VP))) | " +
      "== (@SBAR <1 (/^WH/ <, (WRB < /^(?i:how|why)$/)) <2 @S !<3 __) ]";
  }

  /**
   * The categories which are a predicate of a copula ahead of a clause,
   * as in "the goal is a tool to provide" or "it is important to win".
   */
  public static final String COPULAR_PREDICATE_CATEGORIES = "/^(?:VP|ADJP|NP|UCP|PP|WHADJP|WHNP)$/";

  /** A clause which is the predicate of a copula, among the children of a VP. */
  static final TregexPattern clausalPredicateTregex =
    TregexPattern.compile("VP < (/^(?:VB|AUX)/ < " + EnglishPatterns.copularWordRegex + " $++ (" + clausalPredicate("head") + ")) " +
                          "!< " + COPULAR_PREDICATE_CATEGORIES + " !< (/^(?:ADVP|PRT)/ < (/^(?:RB|RP|IN|NN|JJ|WRB)/ < " + COPULAR_ADVERB_REGEX + "))");

  /**
   * We use this to avoid making a -TMP or -ADV the head of a copular phrase.
   * For example, in the sentence "It is hands down the best dessert ...",
   * we want to avoid using "hands down" as the head.
   */
  static final Predicate<Tree> REMOVE_TMP_AND_ADV = tree -> {
    if (tree == null)
      return false;
    Label label = tree.label();
    if (label == null)
      return false;
    if (label.value().contains("-TMP") || label.value().contains("-ADV"))
      return false;
    if (label.value().startsWith("VP") && noVerbOverTempTregex.matcher(tree).matches()) {
      return false;
    }
    return true;
  };

  /**
   * Determine which daughter of the current parse tree is the
   * head.  It assumes that the daughters already have had their
   * heads determined.  Uses special rule for VP heads
   *
   * @param t The parse tree to examine the daughters of.
   *          This is assumed to never be a leaf
   * @return The parse tree that is the head
   */
  @Override
  protected Tree determineNonTrivialHead(Tree t, Tree parent) {
    String motherCat = tlp.basicCategory(t.label().value());

    if (DEBUG) {
      log.info("At " + motherCat + ", my parent is " + parent);
    }

    // Some conj expressions seem to make more sense with the "not" or
    // other key words as the head.  For example, "and not" means
    // something completely different than "and".  Furthermore,
    // downstream code was written assuming "not" would be the head...
    if (motherCat.equals("ADVP")) {
      TregexMatcher matcher = headOfADVPTregex.matcher(t);
      if (matcher.matchesAt(t)) {
        return matcher.getNode("head");
      }
      // a wh-adverb moved back after a copula is the head of its ADVP
      // when it comes last, as in "know just where it was".  In "how
      // terrific they are" or "how useful it is", the head is the
      // adjective, as for any other ADVP
      Tree lastKid = t.lastChild();
      if (lastKid.value().equals("WRB")) {
        return lastKid;
      }
    }

    if (motherCat.equals("PP")) {
      TregexMatcher matcher = headOfMeasureBeforePrepTregex.matcher(t);
      if (matcher.matchesAt(t)) {
        return matcher.getNode("head");
      }
    }

    if (motherCat.equals("CONJP")) {
      for (TregexPattern pattern : headOfConjpTregex) {
        TregexMatcher matcher = pattern.matcher(t);
        if (matcher.matchesAt(t)) {
          return matcher.getNode("head");
        }
      }
      // if none of the above patterns match, use the standard method
    }

    if (motherCat.equals("SBARQ") || motherCat.equals("SINV")) {
      if (!makeCopulaHead) {
        for (TregexPattern pattern : headOfCopulaTregex) {
          TregexMatcher matcher = pattern.matcher(t);
          if (matcher.matchesAt(t)) {
            return matcher.getNode("head");
          }
        }
        TregexMatcher matcher = headOfInvertedCopulaTregex.matcher(t);
        if (matcher.matchesAt(t)) {
          return matcher.getNode("head");
        }
      }
      // if none of the above patterns match, use the standard method
    }

    // a verbless clause, such as the headline "Stocks on the rise" or
    // the absolute "with Bush in office", has its predicate as the head.
    // A small clause under a verb, as in "consider him in charge",
    // keeps its subject as the head, since the subject is the object
    // of that verb, but after a comma under a VP the clause is an
    // absolute, as in "wrote letters, this one in plain English".
    // Under an SBAR other than "with" or "without", the clause usually
    // has no subject, as in "though long a leader in the business", so
    // the first NP is the predicate there
    if (motherCat.equals("S") && !isSmallClauseOrSubjectless(t, parent)) {
      Tree predicate = predicateOfVerblessClause(t);
      if (predicate != null) {
        return predicate;
      }
    }

    // do VPs with auxiliary as special case
    if ((motherCat.equals("VP") || motherCat.equals("SQ") || motherCat.equals("SINV"))) {
      Tree[] kids = t.children();
      // try to find if there is an auxiliary verb

      if (DEBUG) {
        log.info("Semantic head finder: at VP");
        log.info("Class is " + t.getClass().getName());
        t.pennPrint(System.err);
        //log.info("hasVerbalAuxiliary = " + hasVerbalAuxiliary(kids, verbalAuxiliaries));
      }

      // looks for auxiliaries
      Tree[] tmpFilteredChildren = null;
      if (hasVerbalAuxiliary(kids, verbalAuxiliaries, true) || hasPassiveProgressiveAuxiliary(kids)) {
        // String[] how = new String[] {"left", "VP", "ADJP", "NP"};
        // Including NP etc seems okay for copular sentences but is
        // problematic for other auxiliaries, like 'he has an answer'
        String[] how ;
        if (hasVerbalAuxiliary(kids, copulars, true)) {
          // Only allow ADJP in copular constructions
          // In constructions like "It gets cold", "get" should be the head
          how = new String[]{ "left", "VP", "ADJP" };
        } else {
          how = new String[]{ "left", "VP" };
        }

        if (tmpFilteredChildren == null) {
          tmpFilteredChildren = ArrayUtils.filter(kids, REMOVE_TMP_AND_ADV);
        }
        Tree pti = traverseLocate(tmpFilteredChildren, how, false);
        if (DEBUG) {
          log.info("Determined head (case 1) for " + t.value() + " is: " + pti);
        }
        if (pti != null) {
          return pti;
        // } else {
          // log.info("------");
          // log.info("SemanticHeadFinder failed to reassign head for");
          // t.pennPrint(System.err);
          // log.info("------");
        }
      }

      // looks for copular verbs
      if (hasVerbalAuxiliary(kids, copulars, false) && ! isExistential(t, parent) && ! isWHQ(t, parent)) {
        String[][] how;
        if (motherCat.equals("SQ")) {
          how = new String[][]{{"right", "VP", "ADJP", "NP", "UCP", "PP", "WHADJP", "WHNP"}};
        } else {
          how = new String[][]{{"left", "VP", "ADJP", "NP", "UCP", "PP", "WHADJP", "WHNP"}};
        }
        // Avoid undesirable heads by filtering them from the list of potential children
        if (tmpFilteredChildren == null) {
          tmpFilteredChildren = ArrayUtils.filter(kids, REMOVE_TMP_AND_ADV);
        }
        Tree pti = null;
        for (int i = 0; i < how.length && pti == null; i++) {
          pti = traverseLocate(tmpFilteredChildren, how[i], false);
        }
        // In SQ, only allow an NP to become head if there is another one to the left (then it's probably predicative)
        if (motherCat.equals("SQ") && pti != null && pti.label() != null && pti.label().value().startsWith("NP")) {
            boolean foundAnotherNp = false;
            for (Tree kid : kids) {
              if (kid == pti) {
                break;
              } else if (kid.label() != null && kid.label().value().startsWith("NP")) {
                foundAnotherNp = true;
                break;
              }
            }
          if ( ! foundAnotherNp) {
            // The NP is the subject, so look for a PP predicate after it,
            // as in "Is the diplomat in Baghdad now?"
            Tree subject = pti;
            pti = null;
            boolean afterSubject = false;
            for (Tree kid : tmpFilteredChildren) {
              if (kid == subject) {
                afterSubject = true;
              } else if (afterSubject && kid.label() != null) {
                String category = tlp.basicCategory(kid.label().value());
                if (category.equals("PP") || category.equals("UCP")) {
                  pti = kid;
                  break;
                }
              }
            }
          }
        }

        // An adverb of place or direction is the predicate when there is
        // no other predicate, as in "he is here" or "is he here?"
        if (pti == null) {
          for (Tree kid : tmpFilteredChildren) {
            if (copularAdverbTregex.matcher(kid).matches()) {
              pti = kid;
              break;
            }
          }
        }

        // A clause is the predicate when there is no other predicate, as
        // in "our goal is to provide tools" or "the problem is that
        // customers leave"
        if (pti == null && motherCat.equals("VP")) {
          TregexMatcher matcher = clausalPredicateTregex.matcher(t);
          if (matcher.matchesAt(t)) {
            pti = matcher.getNode("head");
          }
        }

        if (DEBUG) {
          log.info("Determined head (case 2) for " + t.value() + " is: " + pti);
        }
        if (pti != null) {
          return pti;
        } else {
          if (DEBUG) {
            log.info("------");
            log.info("SemanticHeadFinder failed to reassign head for");
            t.pennPrint(System.err);
            log.info("------");
          }
        }
      }
    }

    Tree hd = super.determineNonTrivialHead(t, parent);

    /* ----
    // This should now be handled at the AbstractCollinsHeadFinder level, so see if we can comment this out
    // Heuristically repair punctuation heads
    Tree[] hdChildren = hd.children();
    if (hdChildren != null && hdChildren.length > 0 &&
        hdChildren[0].isLeaf()) {
      if (tlp.isPunctuationWord(hdChildren[0].label().value())) {
         Tree[] tChildren = t.children();
         if (DEBUG) {
           System.err.printf("head is punct: %s\n", hdChildren[0].label());
         }
         for (int i = tChildren.length - 1; i >= 0; i--) {
           if (!tlp.isPunctuationWord(tChildren[i].children()[0].label().value())) {
             hd = tChildren[i];
             if (DEBUG) {
               System.err.printf("New head of %s is %s%n", hd.label(), hd.children()[0].label());
             }
             break;
           }
         }
      }
    }
    */

    if (DEBUG) {
      log.info("Determined head (case 3) for " + t.value() + " is: " + hd);
    }
    return hd;
  }

  private static final Set<String> VERBLESS_CLAUSE_BLOCKERS =
    Generics.newHashSet(Arrays.asList("VP", "S", "SBAR", "SINV", "SQ", "SBARQ", "FRAG", "ADJP", "UCP", "TO"));

  private static final Pattern WITH_ABSOLUTE = Pattern.compile("(?i)with|without");

  /**
   * True if the S t is a small clause, under a VP with no comma before
   * it, or is probably missing its subject, under an SBAR other than
   * "with" or "without"
   */
  private boolean isSmallClauseOrSubjectless(Tree t, Tree parent) {
    if (parent == null) {
      return false;
    }
    String category = tlp.basicCategory(parent.label().value());
    if (category.equals("VP")) {
      return !followsComma(t, parent);
    }
    if (!category.equals("SBAR")) {
      return false;
    }
    for (Tree kid : parent.children()) {
      if (kid.value().equals("IN") && kid.numChildren() == 1 &&
          WITH_ABSOLUTE.matcher(kid.firstChild().value()).matches()) {
        return false;
      }
    }
    return true;
  }

  private static boolean followsComma(Tree t, Tree parent) {
    Tree[] kids = parent.children();
    for (int i = 1; i < kids.length; ++i) {
      if (kids[i] == t) {
        return kids[i - 1].value().equals(",");
      }
    }
    return false;
  }

  /**
   * Adverbs which modify a verbless clause rather than being its
   * predicate, as in "with the monthly level never more than 21.4%".
   * "notwithstanding" is the case marker of the NP before it
   */
  private static final Set<String> NON_PREDICATE_ADVERBS =
    Generics.newHashSet(Arrays.asList("not", "never", "also", "still", "just", "only", "even",
                                      "almost", "nearly", "already", "always", "ever", "often",
                                      "now", "then", "too", "however", "perhaps", "probably",
                                      "notwithstanding", "withstanding"));

  private static boolean isNonPredicateAdverb(Tree advp) {
    for (Tree leaf : advp.getLeaves()) {
      if (!NON_PREDICATE_ADVERBS.contains(leaf.value().toLowerCase())) {
        return false;
      }
    }
    return true;
  }

  /**
   * Returns the first PP, ADVP or NP after the subject of an S with no
   * verb, or null if t is not such a clause.  An ADJP predicate is
   * already the head of an S, so a clause with an ADJP is left alone.
   * A temporal NP or an ADVP such as "never" is not a predicate, and an
   * existential "there" is not a subject.  A manner adverb in -ly with
   * another predicate after it modifies that predicate, as in
   * "headphones jauntily in place", so it is skipped as well.
   */
  private Tree predicateOfVerblessClause(Tree t) {
    for (Tree kid : t.children()) {
      if (kid.isLeaf() || kid.label() == null ||
          VERBLESS_CLAUSE_BLOCKERS.contains(tlp.basicCategory(kid.label().value()))) {
        return null;
      }
    }
    Tree subject = null;
    List<Tree> candidates = new ArrayList<>();
    for (Tree kid : t.children()) {
      String value = kid.label().value();
      String category = tlp.basicCategory(value);
      if (subject == null) {
        if (category.equals("NP") && !value.contains("-TMP")) {
          if (kid.numChildren() == 1 && kid.firstChild().value().equals("EX")) {
            return null;
          }
          subject = kid;
        }
      } else if ((category.equals("PP") || category.equals("NP") ||
                  (category.equals("ADVP") && !isNonPredicateAdverb(kid))) &&
                 !value.contains("-TMP")) {
        candidates.add(kid);
      }
    }
    for (int i = 0; i < candidates.size(); ++i) {
      Tree candidate = candidates.get(i);
      if (i + 1 < candidates.size() && isMannerAdverb(candidate)) {
        continue;
      }
      return candidate;
    }
    return null;
  }

  /** An ADVP of a single adverb in -ly, such as "jauntily" */
  private boolean isMannerAdverb(Tree advp) {
    if (!tlp.basicCategory(advp.label().value()).equals("ADVP") || advp.numChildren() != 1) {
      return false;
    }
    Tree adverb = advp.firstChild();
    return adverb.value().equals("RB") && adverb.numChildren() == 1 &&
      adverb.firstChild().value().toLowerCase().endsWith("ly");
  }

  /* Checks whether the tree t is an existential constituent
   * There are two cases:
   * -- affirmative sentences in which "there" is a left sister of the VP
   * -- questions in which "there" is a daughter of the SQ.
   *
   */
  private boolean isExistential(Tree t, Tree parent) {
    if (DEBUG) {
      log.info("isExistential: " + t + ' ' + parent);
    }
    boolean toReturn = false;
    String motherCat = tlp.basicCategory(t.label().value());
    // affirmative case
    if (motherCat.equals("VP") && parent != null) {
      //take t and the sisters
      Tree[] kids = parent.children();
      // iterate over the sisters before t and checks if existential
      for (Tree kid : kids) {
        if (!kid.value().equals("VP")) {
          List<Label> tags = kid.preTerminalYield();
          for (Label tag : tags) {
            if (tag.value().equals("EX")) {
              toReturn = true;
            }
          }
        } else {
          break;
        }
      }
    }
    // question case
    else if (motherCat.startsWith("SQ") && parent != null) {
      //take the daughters
      Tree[] kids = parent.children();
      // iterate over the daughters and checks if existential
      for (Tree kid : kids) {
        if (!kid.value().startsWith("VB")) {//not necessary to look into the verb
          List<Label> tags = kid.preTerminalYield();
          for (Label tag : tags) {
            if (tag.value().equals("EX")) {
              toReturn = true;
            }
          }
        }
      }
    }

    if (DEBUG) {
      log.info("decision " + toReturn);
    }

    return toReturn;
  }


  /* Is the tree t a WH-question?
   *  At present this is only true if the tree t is a SQ having a WH.* sister
   *  and headed by a SBARQ.
   * (It was changed to looser definition in Feb 2006.)
   *
   */
  private static final Pattern ADJUNCT_WH_ADVERB = Pattern.compile("(?i)why|how|when");

  /**
   * A WHADVP whose wh-word is why, how or when is an adjunct of the
   * question, not its predicate, so the copula in the question can still
   * have a predicate of its own.
   */
  private static boolean isAdjunctWHADVP(Tree t) {
    if (!t.value().startsWith("WHADVP")) {
      return false;
    }
    for (Tree kid : t.children()) {
      if (kid.isPreTerminal() && kid.value().equals("WRB") && ADJUNCT_WH_ADVERB.matcher(kid.firstChild().value()).matches()) {
        return true;
      }
    }
    return false;
  }

  private static boolean isWHQ(Tree t, Tree parent) {
    if (t == null) {
      return false;
    }
    boolean toReturn = false;
    if (t.value().startsWith("SQ")) {
      if (parent != null && parent.value().equals("SBARQ")) {
        Tree[] kids = parent.children();
        for (Tree kid : kids) {
          // looks for a WH.*, other than a why, how or when, which is an
          // adjunct, as in "Why is the woman always from Ohio?"
          if (kid.value().startsWith("WH") && !isAdjunctWHADVP(kid)) {
            toReturn = true;
          }
        }
      }
    }

    if (DEBUG) {
      log.info("in isWH, decision: " + toReturn + " for node " + t);
    }

    return toReturn;
  }

  private boolean isVerbalAuxiliary(Tree preterminal, Set<String> verbalSet, boolean allowJustTagMatch) {
    if (preterminal.isPreTerminal()) {
      Label kidLabel = preterminal.label();
      String tag = null;
      if (kidLabel instanceof HasTag) {
        tag = ((HasTag) kidLabel).tag();
      }
      if (tag == null) {
        tag = preterminal.value();
      }
      Label wordLabel = preterminal.firstChild().label();
      String word = null;
      if (wordLabel instanceof HasWord) {
        word = ((HasWord) wordLabel).word();
      }
      if (word == null) {
        word = wordLabel.value();
      }

      if (DEBUG) {
        log.info("Checking " + preterminal.value() + " head is " + word + '/' + tag);
      }
      String lcWord = word.toLowerCase();
      if (allowJustTagMatch && unambiguousAuxiliaryTags.contains(tag) || verbalTags.contains(tag) && verbalSet.contains(lcWord)) {
        if (DEBUG) {
          log.info("isAuxiliary found desired type of aux");
        }
        return true;
      }
    }
    return false;
  }

  /**
   * Returns true if this tree is a preterminal that is a verbal auxiliary.
   *
   * @param t A tree to examine for being an auxiliary.
   * @return Whether it is a verbal auxiliary (be, do, have, get)
   */
  public boolean isVerbalAuxiliary(Tree t) {
    return isVerbalAuxiliary(t, verbalAuxiliaries, true);
  }


  // now overly complex so it deals with coordinations.  Maybe change this class to use tregrex?
  private boolean hasPassiveProgressiveAuxiliary(Tree[] kids) {
    if (DEBUG) {
      log.info("Checking for passive/progressive auxiliary");
    }
    boolean foundPassiveVP = false;
    boolean foundPassiveAux = false;
    for (Tree kid : kids) {
      if (DEBUG) {
        log.info("  checking in " + kid);
      }
      if (isVerbalAuxiliary(kid, passiveAuxiliaries, false)) {
          foundPassiveAux = true;
      } else if (kid.isPhrasal()) {
        Label kidLabel = kid.label();
        String cat = null;
        if (kidLabel instanceof HasCategory) {
          cat = ((HasCategory) kidLabel).category();
        }
        if (cat == null) {
          cat = kid.value();
        }
        if ( ! cat.startsWith("VP")) {
          continue;
        }
        if (DEBUG) {
          log.info("hasPassiveProgressiveAuxiliary found VP");
        }
        Tree[] kidkids = kid.children();
        boolean foundParticipleInVp = false;
        for (Tree kidkid : kidkids) {
          if (DEBUG) {
            log.info("  hasPassiveProgressiveAuxiliary examining " + kidkid);
          }
          if (kidkid.isPreTerminal()) {
            Label kidkidLabel = kidkid.label();
            String tag = null;
            if (kidkidLabel instanceof HasTag) {
              tag = ((HasTag) kidkidLabel).tag();
            }
            if (tag == null) {
              tag = kidkid.value();
            }
            // we allow in VBD because of frequent tagging mistakes
            if ("VBN".equals(tag) || "VBG".equals(tag) || "VBD".equals(tag)) {
              foundPassiveVP = true;
              if (DEBUG) {
                log.info("hasPassiveAuxiliary found VBN/VBG/VBD VP");
              }
              break;
            } else if ("CC".equals(tag) && foundParticipleInVp) {
              foundPassiveVP = true;
              if (DEBUG) {
                log.info("hasPassiveAuxiliary [coordination] found (VP (VP[VBN/VBG/VBD] CC");
              }
              break;
            }
          } else if (kidkid.isPhrasal()) {
            String catcat = null;
            if (kidLabel instanceof HasCategory) {
              catcat = ((HasCategory) kidLabel).category();
            }
            if (catcat == null) {
              catcat = kid.value();
            }
            if ("VP".equals(catcat)) {
              if (DEBUG) {
                log.info("hasPassiveAuxiliary found (VP (VP)), recursing");
              }
              foundParticipleInVp = vpContainsParticiple(kidkid);
            } else if (("CONJP".equals(catcat) || "PRN".equals(catcat)) && foundParticipleInVp) { // occasionally get PRN in CONJ-like structures
              foundPassiveVP = true;
              if (DEBUG) {
                log.info("hasPassiveAuxiliary [coordination] found (VP (VP[VBN/VBG/VBD] CONJP");
              }
              break;
            }
          }
        }
      }
      if (foundPassiveAux && foundPassiveVP) {
        break;
      }
    } // end for (Tree kid : kids)
    if (DEBUG) {
      log.info("hasPassiveProgressiveAuxiliary returns " + (foundPassiveAux && foundPassiveVP));
    }
    return foundPassiveAux && foundPassiveVP;
  }

  private static boolean vpContainsParticiple(Tree t) {
    for (Tree kid : t.children()) {
      if (DEBUG) {
        log.info("vpContainsParticiple examining " + kid);
      }
      if (kid.isPreTerminal()) {
        Label kidLabel = kid.label();
        String tag = null;
        if (kidLabel instanceof HasTag) {
          tag = ((HasTag) kidLabel).tag();
        }
        if (tag == null) {
          tag = kid.value();
        }
        if ("VBN".equals(tag) || "VBG".equals(tag) || "VBD".equals(tag)) {
          if (DEBUG) {
            log.info("vpContainsParticiple found VBN/VBG/VBD VP");
          }
          return true;
        }
      }
    }
    return false;
  }


  /** This looks to see whether any of the children is a preterminal headed by a word
   *  which is within the set verbalSet (which in practice is either
   *  auxiliary or copula verbs).  It only returns true if it's a preterminal head, since
   *  you don't want to pick things up in phrasal daughters.  That is an error.
   *
   * @param kids The child trees
   * @param verbalSet The set of words
   * @param allowTagOnlyMatch If true, it's sufficient to match on an unambiguous auxiliary tag.
   *                          Make true iff verbalSet is "all auxiliaries"
   * @return Returns true if one of the child trees is a preterminal verb headed
   *      by a word in verbalSet
   */
  private boolean hasVerbalAuxiliary(Tree[] kids, Set<String> verbalSet, boolean allowTagOnlyMatch) {
    if (DEBUG) {
      log.info("Checking for verbal auxiliary");
    }
    for (Tree kid : kids) {
      if (DEBUG) {
        log.info("  checking in " + kid);
      }
      if (isVerbalAuxiliary(kid, verbalSet, allowTagOnlyMatch)) {
        return true;
      }
    }
    if (DEBUG) {
      log.info("hasVerbalAuxiliary returns false");
    }
    return false;
  }


  private static final long serialVersionUID = 5721799188009249808L;

}
