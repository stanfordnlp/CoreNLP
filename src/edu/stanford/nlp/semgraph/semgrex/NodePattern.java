package edu.stanford.nlp.semgraph.semgrex;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import edu.stanford.nlp.ling.AnnotationLookup;
import edu.stanford.nlp.ling.IndexedWord;
import edu.stanford.nlp.semgraph.SemanticGraph;
import edu.stanford.nlp.semgraph.SemanticGraphEdge;
import edu.stanford.nlp.util.Pair;
import edu.stanford.nlp.util.Quintuple;
import edu.stanford.nlp.util.Triple;
import edu.stanford.nlp.util.VariableStrings;
import edu.stanford.nlp.util.logging.Redwood;

/**
 * A single node description in a semgrex pattern, such as {@code {word:foo}=a},
 * together with the relation, and optionally the graph, by which the node is reached.
 */
public class NodePattern extends SemgrexPattern  {

  /** A logger for this class */
  private static final Redwood.RedwoodChannels log = Redwood.channels(NodePattern.class);

  private static final long serialVersionUID = -5981133879119233896L;

  /** The relation by which this node is reached from its parent pattern */
  private final GraphRelation reln;
  /** The graph the relation is searched in, or null to use the current graph */
  private final SemgrexGraphName graphName;
  /** Whether the node description is negated, as in {@code !{word:foo}} */
  private final boolean negDesc;
  /**
   *  A list of Attribute - key, case_sensitive_pattern, case_insensitive_pattern, mode
   *
   *  If the type of the entry is a String, then string comparison is safe.
   *  If the type is a Boolean, it will always either match or not match corresponding to the Boolean value.
   *  Otherwise, the type will be a Pattern, and you must use Pattern.matches().
   */
  private final List<Attribute> attributes;
  /**
   * Attributes which represent Maps (eg CoNLLUFeats)
   * and only partial matches are necessary
   */
  private final List<Pair<String, Attribute>> partialAttributes;
  /** Attributes of Map valued annotations where the map key is a regex or {@code __} */
  private final List<RegexPartialAttribute> regexPartialAttributes;
  /** Whether the description includes {@code $}, requiring the node to be a root */
  private final boolean isRoot;
  /** Whether this node was given a name with {@code =name} */
  private final boolean isLink;
  /** Whether the description includes {@code #}, requiring the node to be the empty word */
  private final boolean isEmpty;
  /** The name given with {@code =name}, or null */
  private final String name;
  /** The attribute description, as it would be written in a pattern */
  private final String descString;

  /**
   * Builds a node pattern from the attributes parsed out of a node description.
   *
   * @param r the relation by which this node is reached
   * @param graphName the graph to search the relation in, or null for the current graph
   * @param negDesc whether the node description is negated
   * @param attrs the attributes of the node description
   * @param isLink whether the node is named
   * @param name the node's name, or null
   * @throws SemgrexParseException if a variable group is used with a regex map key
   */
  public NodePattern(GraphRelation r, SemgrexGraphName graphName, boolean negDesc,
                     NodeAttributes attrs, boolean isLink, String name) {
    this.reln = r;
    this.graphName = graphName;
    this.negDesc = negDesc;
    this.isLink = isLink;
    // order the attributes so that the pattern stays the same when
    // printing a compiled pattern
    this.attributes = new ArrayList<>();
    // same with partial attributes
    this.partialAttributes = new ArrayList<>();
    this.regexPartialAttributes = new ArrayList<>();

    StringBuilder descBuilder = new StringBuilder();
    descBuilder.append("{");
    for (Quintuple<String, String, AttributeMode, List<Pair<Integer, String>>, Boolean> entry : attrs.attributes()) {
      String key = entry.first();
      String value = entry.second();
      AttributeMode mode = entry.third();
      List<Pair<Integer, String>> varGroups = entry.fourth();
      boolean alwaysCaseInsensitive = entry.fifth();

      // Add the attributes for this key
      if (value.equals("__")) {
        attributes.add(new Attribute(key, true, true, mode, varGroups));
      } else if (value.matches("/.*/")) {
        attributes.add(buildRegexAttribute(key, value, mode, varGroups, alwaysCaseInsensitive));
      } else if (alwaysCaseInsensitive) {
        value = "/" + value + "/";
        attributes.add(buildRegexAttribute(key, value, mode, varGroups, alwaysCaseInsensitive));
      } else { // raw description
        attributes.add(new Attribute(key, value, value, mode, varGroups));
      }

      if (descBuilder.length() != 1)
        descBuilder.append(";");
      descBuilder.append(key + mode.separator() + value + varGroupString(varGroups));
    }

    // gather the contains descriptions by annotation, so that a node
    // written with several keys in one map prints as one map rather than
    // as several maps of one key each
    Map<String, StringBuilder> containsDesc = new LinkedHashMap<>();

    for (Quintuple<String, String, String, AttributeMode, List<Pair<Integer, String>>> entry : attrs.contains()) {
      String annotation = entry.first();
      String key = entry.second();
      String value = entry.third();
      AttributeMode mode = entry.fourth();
      List<Pair<Integer, String>> varGroups = entry.fifth();

      final Attribute attr;
      if (key.equals("__") || key.matches("/.*/")) {
        // TODO: a regex over the keys of the map can match more than one
        // entry, so it is not clear which one a variable group should
        // capture.  Rejecting it beats silently binding nothing.
        if (!varGroups.isEmpty()) {
          throw new SemgrexParseException("Cannot use a variable group on " + annotation + ":{" + key + mode.separator() + value +
                                          "} ... variable groups are not supported when the key of the map is itself a regex");
        }
        String keyPattern = key.equals("__") ? "/.*/" : key;
        regexPartialAttributes.add(new RegexPartialAttribute(annotation, keyPattern, value, mode));
      } else {
        // Add the attributes for this key
        if (value.equals("__")) {
          attr = new Attribute(key, true, true, mode, varGroups);
        } else if (value.matches("/.*/")) {
          attr = buildRegexAttribute(key, value, mode, varGroups, false);
        } else { // raw description
          attr = new Attribute(key, value, value, mode, varGroups);
        }
        partialAttributes.add(new Pair<>(annotation, attr));
      }

      StringBuilder desc = containsDesc.get(annotation);
      if (desc == null) {
        desc = new StringBuilder();
        containsDesc.put(annotation, desc);
      } else {
        desc.append(";");
      }
      desc.append(key).append(mode.separator()).append(value).append(varGroupString(varGroups));
    }

    for (Map.Entry<String, StringBuilder> desc : containsDesc.entrySet()) {
      if (descBuilder.length() != 1)
        descBuilder.append(";");
      descBuilder.append(desc.getKey() + ":{" + desc.getValue() + "}");
    }

    if (attrs.root()) {
      if (descBuilder.length() != 1)
        descBuilder.append(";");
      descBuilder.append("$");
    }
    if (attrs.empty()) {
      if (descBuilder.length() != 1)
        descBuilder.append(";");
      descBuilder.append("#");
    }
    descBuilder.append('}');
    this.descString = descBuilder.toString();

    this.name = name;
    this.isRoot = attrs.root();
    this.isEmpty = attrs.empty();
  }

  /**
   * Rebuilds the "#0%name" suffixes of an attribute, so that a compiled
   * pattern prints the way it was written
   */
  private static String varGroupString(List<Pair<Integer, String>> varGroups) {
    StringBuilder sb = new StringBuilder();
    for (Pair<Integer, String> varGroup : varGroups) {
      sb.append("#").append(varGroup.first()).append("%").append(varGroup.second());
    }
    return sb.toString();
  }

  /**
   * Tests the value to see if it's really a regex, or just a string wrapped in regex.
   * Return an Attribute which matches this expression
   */
  private Attribute buildRegexAttribute(String key, String value, AttributeMode mode, List<Pair<Integer, String>> varGroups, boolean alwaysCaseInsensitive) {
    boolean isRegexp = false;
    for (int i = 1; i < value.length() - 1; ++i) {
      char chr = value.charAt(i);
      if ( !( (chr >= 'A' && chr <= 'Z') || (chr >= 'a' && chr <= 'z') || (chr >= '0' && chr <= '9') ) ) {
        isRegexp = true;
        break;
      }
    }
    String patternContent = value.substring(1, value.length() - 1);
    if (alwaysCaseInsensitive) {
      return new Attribute(key,
                           Pattern.compile(patternContent, Pattern.CASE_INSENSITIVE),
                           Pattern.compile(patternContent, Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE),
                           mode, varGroups);
    } else if (isRegexp) {
      return new Attribute(key,
                           Pattern.compile(patternContent),
                           Pattern.compile(patternContent, Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE),
                           mode, varGroups);
    } else {
      return new Attribute(key, patternContent, patternContent, mode, varGroups);
    }
  }

  private static boolean checkVarMatch(String key, String matchedString,
                                       VariableStrings variableStrings, VariableStrings tempVariableStrings) {
    String existingString = variableStrings.getString(key);
    if (existingString == null) {
      existingString = tempVariableStrings.getString(key);
    }
    if (existingString != null && !existingString.equals(matchedString)) {
      return false;
    }
    if (matchedString != null) {
      tempVariableStrings.setVar(key, matchedString);
    }
    return true;
  }

  private boolean checkAttributeMatch(Attribute attr, boolean ignoreCase, String nodeValue,
                                      VariableStrings variableStrings, VariableStrings tempVariableStrings) {
    if (nodeValue == null) {
      // treat non-existent attributes as having matched a negated
      // expression, so for example `cpos!:NUM` matches not having a cpos
      // at all.  an optional attribute passes for the same reason, which
      // is the whole point of it: `cpos?:NUM` is NUM or nothing
      return attr.mode.matchesMissing();
    }

    // Get the node pattern
    Object toMatch = ignoreCase ? attr.caseless : attr.cased;
    boolean matches;
    if (toMatch instanceof Boolean) {
      matches = ((Boolean) toMatch);

      if (matches) {
        for (Pair<Integer, String> varGroup : attr.variableGroups) {
          // TODO possibly a bug here - it is not honoring ignoreCase
          String matchedString = nodeValue;
          String key = varGroup.second();
          if (!checkVarMatch(key, matchedString, variableStrings, tempVariableStrings)) {
            matches = false;
            break;
          }
        }
      }
    } else if (toMatch instanceof String) {
      if (ignoreCase) {
        matches = nodeValue.equalsIgnoreCase(toMatch.toString());
      } else {
        matches = nodeValue.equals(toMatch.toString());
      }

      if (matches) {
        for (Pair<Integer, String> varGroup : attr.variableGroups) {
          // TODO possibly a bug here - it is not honoring ignoreCase
          String matchedString = nodeValue;
          String key = varGroup.second();
          if (!checkVarMatch(key, matchedString, variableStrings, tempVariableStrings)) {
            matches = false;
            break;
          }
        }
      }
    } else if (toMatch instanceof Pattern) {
      Matcher matcher = ((Pattern) toMatch).matcher(nodeValue);
      if (matcher.matches()) {
        matches = true;
        for (Pair<Integer, String> varGroup : attr.variableGroups) {
          String matchedString = matcher.group(varGroup.first());
          String key = varGroup.second();
          if (!checkVarMatch(key, matchedString, variableStrings, tempVariableStrings)) {
            matches = false;
            break;
          }
        }
      } else {
        matches = false;
      }
    } else {
      throw new IllegalStateException("Unknown matcher type: " + toMatch + " (of class + " + toMatch.getClass() + ")");
    }
    if (attr.mode.negated()) {
      matches = !matches;
    }
    return matches;
  }

  /**
   * Tests whether a node satisfies this node description, taking a negated
   * description into account.  Relations are not checked.
   * Strings captured by variable groups are recorded in {@code tempVariableStrings}.
   *
   * @param node the node to test
   * @param sg the graph containing the node, used to check whether the node is a root
   * @param ignoreCase whether to compare attributes case insensitively
   * @param variableStrings variable values already bound by the match so far
   * @param tempVariableStrings where variable values captured by this node are recorded
   * @return whether the node matches this description
   */
  @SuppressWarnings("unchecked")
  public boolean nodeAttrMatch(IndexedWord node, final SemanticGraph sg, boolean ignoreCase,
                               VariableStrings variableStrings, VariableStrings tempVariableStrings) {
    // System.out.println(node.word());
    if (isRoot) {
      // System.out.println("checking root");
      // if negDesc and we are a root, we can't possibly satisfy the expression, so return false
      // similarly if !negDesc and we are not a root
      // otherwise we fall through so any possible node attributes are matched
      if (negDesc == sg.getRoots().contains(node)) {
        return false;
      }
    }
    if (isEmpty)
      return (negDesc ? !node.equals(IndexedWord.NO_WORD) : node.equals(IndexedWord.NO_WORD));

    // log.info("Attributes are: " + attributes);
    for (Attribute attr : attributes) {
      String key = attr.key;
      // System.out.println(key);
      String nodeValue;
      // if (key.equals("idx"))
      // nodeValue = Integer.toString(node.index());
      // else {

      Class c = Env.lookupAnnotationKey(env, key);
      //find class for the key

      Object value = node.get(c);
      if (value == null)
        nodeValue = null;
      else
        nodeValue = value.toString();
      // }
      // System.out.println(nodeValue);

      boolean matches = checkAttributeMatch(attr, ignoreCase, nodeValue, variableStrings, tempVariableStrings);

      if (!matches) {
        // System.out.println("doesn't match");
        // System.out.println("");
        return negDesc;
      }
    }
    for (Pair<String, Attribute> partialAttribute : partialAttributes) {
      String annotation = partialAttribute.first();
      Attribute attr = partialAttribute.second();

      Class clazz = Env.lookupAnnotationKey(env, annotation);
      Object rawmap = node.get(clazz);
      final String nodeValue;
      if (rawmap == null) {
        nodeValue = null;
      } else {
        if (!(rawmap instanceof Map))
          throw new RuntimeException("Can only use partial attributes with Maps... this should have been checked at creation time!");
        Map<String, ?> map = (Map) rawmap;

        // TODO: allow for regex match on the keys?
        Object value = map.get(attr.key);
        nodeValue = (value == null) ? null : value.toString();
      }

      boolean matches = checkAttributeMatch(attr, ignoreCase, nodeValue, variableStrings, tempVariableStrings);
      if (!matches) {
        return negDesc;
      }
    }
    for (RegexPartialAttribute partialAttribute : regexPartialAttributes) {
      Class clazz = Env.lookupAnnotationKey(env, partialAttribute.annotation);
      Object rawmap = node.get(clazz);
      final Map<?, ?> map;
      if (rawmap == null) {
        map = null;
      } else {
        if (!(rawmap instanceof Map))
          throw new RuntimeException("Can only use partial attributes with Maps... this should have been checked at creation time!");
        map = (Map) rawmap;
      }
      // no varGroups here: they are rejected at creation time for a regex key
      boolean matches = partialAttribute.checkMatches(map, ignoreCase);
      if (!matches) {
        return negDesc;
      }
    }

    // System.out.println("matches");
    // System.out.println("");
    return !negDesc;
  }

  /**
   * Returns whether this description includes {@code $}, meaning the node must be a root.
   *
   * @return whether the node is required to be a root
   */
  public boolean isRoot() {
    return isRoot;
  }

  /**
   * Returns whether this description includes {@code #}, meaning the node must be the empty word.
   *
   * @return whether the node is required to be {@link IndexedWord#NO_WORD}
   */
  public boolean isNull() {
    return isEmpty;
  }

  /**
   * What semgrex calls the CoNLL-U columns which people often write by
   * their CoNLL-U names, keyed by the lowercase CoNLL-U name, for the
   * message of an attribute semgrex doesn't know
   */
  private static final Map<String, String> CONLLU_TO_SEMGREX = Map.of(
    "upos", "cpos", "xpos", "tag", "feats", "morphofeatures", "form", "word", "id", "idx");

  /**
   * The message for a node attribute which names no annotation: which
   * attribute it is, and what to write instead when it is a CoNLL-U
   * column name such as upos.
   *
   * @param key the attribute
   * @param semgrex the whole pattern
   * @return the message
   */
  static String unknownAttributeMessage(String key, String semgrex) {
    StringBuilder message = new StringBuilder("Unknown node attribute ").append(key);
    message.append(" in semgrex pattern ").append(semgrex).append(".  ");
    String lower = key.toLowerCase(Locale.ROOT);
    String semgrexName = CONLLU_TO_SEMGREX.get(lower);
    if (semgrexName != null) {
      message.append("Semgrex calls the ").append(lower.toUpperCase(Locale.ROOT)).append(' ').append(semgrexName);
    } else {
      message.append("Attributes are names bound in the pattern's Env and the names in ").append(AnnotationLookup.class.getName())
        .append(", such as word, lemma, cpos (the UPOS), tag (the XPOS), morphofeatures (the FEATS), idx, and ner");
    }
    return message.toString();
  }

  /** The annotations this node looks up a key of, such as morphofeatures in {@code {morphofeatures:{Number:Sing}}} */
  List<String> mapAnnotations() {
    List<String> annotations = new ArrayList<>();
    for (Pair<String, Attribute> partialAttribute : partialAttributes) {
      annotations.add(partialAttribute.first());
    }
    for (RegexPartialAttribute partialAttribute : regexPartialAttributes) {
      annotations.add(partialAttribute.annotation);
    }
    return annotations;
  }

  /** The names of this node's attributes, such as word or lemma, not counting those of map annotations */
  List<String> attributeKeys() {
    List<String> keys = new ArrayList<>();
    for (Attribute attr : attributes) {
      keys.add(attr.key);
    }
    return keys;
  }

  @Override
  public String localString() {
    return toString(true, false);
  }

  @Override
  public String toString() {
    return toString(true, true);
  }

  @Override
  public String toString(boolean hasPrecedence) {
    return toString(hasPrecedence, true);
  }

  /**
   * Returns the relation and node description as they would be written in a pattern.
   * A NodePattern has no children, so both arguments are ignored.
   *
   * @param hasPrecedence ignored
   * @param addChild ignored
   * @return the pattern string, with a leading space
   */
  public String toString(boolean hasPrecedence, boolean addChild) {
    StringBuilder sb = new StringBuilder();
    sb.append(' ');
    if (isNegated()) {
      sb.append('!');
    }
    if (isOptional()) {
      sb.append('?');
    }
    sb.append(relnString());
    sb.append(descriptionString());
    return sb.toString();
  }

  /**
   * The relation this node is reached by, as it is written, or "" for a root.
   *<br>
   * Kept apart from the description so that a HeadedPattern wrapped around
   * this node can print its relations inside the parentheses and the
   * relation which arrives here outside them, the way the pattern was
   * written: ">obj ({} >expl {})".
   */
  String relnString() {
    if (reln == null) {
      return "";
    }
    return reln.toString(graphName) + " ";
  }

  /** The attributes and the name, without the relation which arrives here */
  String descriptionString() {
    StringBuilder sb = new StringBuilder();
    if (negDesc) {
      sb.append('!');
    }
    sb.append(descString);
    if (name != null) {
      sb.append('=').append(name);
    }
    return sb.toString();
  }

  /**
   * Adds the graph this relation is looked for in, and stops the walk there.
   *<br>
   * A relation is looked for in the graph it names, or in whichever graph
   * the search is already in.  At the start of a pattern that is the basic
   * graph, which is what the walk records; further in it depends on what
   * the match crossed to get there, and is only known while matching.
   *<br>
   * Returning true is what stops the walk: the relations below this node
   * are matched from the node this relation found, so they have no say in
   * where a match may begin.  A node the search starts at rather than
   * arrives at has no relation of its own to add, and lets the walk carry
   * on to the relations written off it.
   */
  @Override
  boolean collectStartingGraphs(Set<SemgrexGraphName> names) {
    if (isStartingRelation()) {
      return false;
    }
    names.add(graphName == null ? SemgrexGraphName.BASIC : graphName);
    return true;
  }

  @Override
  void collectRequiredGraphs(Set<SemgrexGraphName> names) {
    if (!isStartingRelation()) {
      names.add(graphName == null ? SemgrexGraphName.BASIC : graphName);
    }
  }

  /**
   * Whether this node is where the search begins rather than one reached by
   * following an edge.  The roots stand for a starting point rather than
   * for a relation of the graph, so there is no graph to look them up in.
   */
  private boolean isStartingRelation() {
    return reln == null || reln.equals(GraphRelation.ROOT) || reln.equals(GraphRelation.ALIGNED_ROOT);
  }

  @Override
  public List<SemgrexPattern> getChildren() {
    return Collections.emptyList();
  }

  /**
   * Returns the name given to this node with {@code =name}.
   *
   * @return the node's name, or null if it has none
   */
  public String getName() {
    return name;
  }

  @Override
  public SemgrexMatcher matcher(SemgrexGraphs graphs, SemgrexGraphName currentGraph, IndexedWord node,
                                Map<String, IndexedWord> namesToNodes,
                                Map<String, String> namesToRelations,
                                Map<String, MatchedEdge> namesToEdges,
                                VariableStrings variableStrings,
                                boolean ignoreCase) {
    // the aligned root starts the search on the other side of the
    // alignment, at that sentence's own root.
    // (throws an exception if that alignment doesn't exist)
    if (reln.equals(GraphRelation.ALIGNED_ROOT)) {
      SemgrexGraphs crossed = graphs.crossAlignment();
      if (crossed == null) {
        throw new IllegalStateException("Semgrex pattern starts at the aligned root, " +
                                        "but it is being matched without an alignment: " + this);
      }
      graphs = crossed;
      node = crossed.getDefault().getFirstRoot();
    }
    if (this.graphName != null) {
      currentGraph = graphName;
    }
    return new NodeMatcher(this, graphs, currentGraph, node,
                           namesToNodes, namesToRelations, namesToEdges,
                           variableStrings, ignoreCase);
  }

  private static class NodeMatcher extends SemgrexMatcher {

    /**
     * when finished = true, it means I have exhausted my potential
     * node match candidates.
     */
    private boolean finished = false;
    /**
     * Whether any child match has been produced for the current candidate node.
     *<br>
     * An optional relation means "with this relation if there is one,
     * otherwise without": every satisfying edge is a match, and the
     * unbound case is only produced when there were none.  Resets with
     * the child iterator, since it is a property of the node being tried
     * rather than of the matcher.
     */
    private boolean matchedAny = false;
    private Iterator<IndexedWord> nodeMatchCandidateIterator = null;
    private final NodePattern myNode;
    private boolean matchedOnce = false;
    private boolean committedVariables = false;
    private VariableStrings localVariableStrings = null;

    private String nextMatchReln = null;
    private SemanticGraphEdge nextMatchEdge = null;
    private IndexedWord nextMatch = null;

    private boolean namedFirst = false;
    private boolean relnNamedFirst = false;
    private boolean edgeNamedFirst = false;

    private final boolean ignoreCase;

    private final SemgrexGraphName currentGraph;
    private final SemanticGraph sg;

    public NodeMatcher(NodePattern n, SemgrexGraphs graphs, SemgrexGraphName currentGraph,
                       IndexedWord node, Map<String, IndexedWord> namesToNodes, Map<String, String> namesToRelations,
                       Map<String, MatchedEdge> namesToEdges,
                       VariableStrings variableStrings, boolean ignoreCase) {
      super(graphs, node, namesToNodes, namesToRelations, namesToEdges, variableStrings);
      myNode = n;
      this.currentGraph = currentGraph;
      this.sg = graphs.get(currentGraph);
      if (this.sg == null) {
        throw new IllegalStateException("Semgrex pattern requested graph " + currentGraph +
                                        ", but that graph is not present: " + this);
      }
      this.ignoreCase = ignoreCase;
      resetChildIter();
    }

    @Override
    void resetChildIter() {
      nodeMatchCandidateIterator = myNode.reln.searchNodeIterator(node, sg);
      if (myNode.reln instanceof GraphRelation.ALIGNMENT)
        ((GraphRelation.ALIGNMENT) myNode.reln).setAlignment(graphs.alignment, graphs.mapsFrom(),
            (GraphRelation.SearchNodeIterator) nodeMatchCandidateIterator);
      finished = false;
      matchedAny = false;
      if (nextMatch != null) {
        decommitVariableGroups();
        decommitNamedNodes();
        decommitNamedRelations();
      }
      nextMatch = null;

    }

    /*
     * goes to the next node in the tree that is a successful match to my
     * description pattern
     */
    // when finished = false; break; is called, it means I successfully matched.
    @SuppressWarnings("null")
    private void goToNextNodeMatch() {
      decommitVariableGroups(); // make sure variable groups are free.
      decommitNamedNodes();
      decommitNamedRelations();
      finished = true;
      // Variable group captures found while trying candidates.  They are
      // kept separate from variableStrings until a candidate matches, at
      // which point commitVariableGroups makes them visible to the rest of
      // the pattern.  Attributes on the same node see each other's captures
      // through here, which is what makes two attributes with the same
      // group name have to agree.
      VariableStrings tempVariableStrings = new VariableStrings();

      while (nodeMatchCandidateIterator.hasNext()) {
        tempVariableStrings.reset();

        if (myNode.reln.getName() != null) {
          String foundReln = namesToRelations.get(myNode.reln.getName());
          nextMatchReln = ((GraphRelation.SearchNodeIterator) nodeMatchCandidateIterator).getReln();
          if ((foundReln != null) && (!nextMatchReln.equals(foundReln))) {
            nextMatch = nodeMatchCandidateIterator.next();
            continue;
          }
        }

        if (myNode.reln.getEdgeName() != null) {
          // an edge named twice must be the same edge both times, in the same graph
          MatchedEdge foundEdge = namesToEdges.get(myNode.reln.getEdgeName());
          nextMatchEdge = ((GraphRelation.SearchNodeIterator) nodeMatchCandidateIterator).getEdge();
          if ((foundEdge != null) && (!foundEdge.isSameEdge(nextMatchEdge, currentGraph))) {
            nextMatch = nodeMatchCandidateIterator.next();
            continue;
          }
        }

        if (!myNode.reln.varGroups.isEmpty()) {
          // the relation's regex groups set variables from the relation of
          // the edge to the candidate, which have to agree with the variables
          // already set, the same as the groups of the node's own attributes
          String candidateReln = ((GraphRelation.SearchNodeIterator) nodeMatchCandidateIterator).getReln();
          List<Pair<String, String>> captures = myNode.reln.captures(candidateReln);
          boolean agrees = captures != null;
          if (agrees) {
            for (Pair<String, String> capture : captures) {
              if (!checkVarMatch(capture.first(), capture.second(), variableStrings, tempVariableStrings)) {
                agrees = false;
                break;
              }
            }
          }
          if (!agrees) {
            nextMatch = nodeMatchCandidateIterator.next();
            continue;
          }
        }

        nextMatch = nodeMatchCandidateIterator.next();
        // log.info("going to next match: " + nextMatch.word() + " " +
        // myNode.descString + " " + myNode.isLink);
        if (myNode.descString.equals("{}") && myNode.isLink) {
          IndexedWord otherNode = namesToNodes.get(myNode.name);
          if (otherNode != null) {
            if (otherNode.equals(nextMatch)) {
              if ( ! myNode.negDesc) {
                finished = false;
                break;
              }
            } else {
              if (myNode.negDesc) {
                finished = false;
                break;
              }
            }
          } else {
            boolean found = myNode.nodeAttrMatch(nextMatch,
                                                 sg,
                                                 ignoreCase, variableStrings, tempVariableStrings);
            if (found) {
              // nodeAttrMatch already checks negDesc, so no need to
              // check for that here
              finished = false;
              break;
            }
          }
        } else { // try to match the description pattern.
          boolean found = myNode.nodeAttrMatch(nextMatch,
                                               sg,
                                               ignoreCase, variableStrings, tempVariableStrings);
          // a name used earlier in the pattern has to be the same node,
          // which also has to satisfy this description
          if (found && myNode.name != null) {
            IndexedWord otherNode = namesToNodes.get(myNode.name);
            if (otherNode != null && !otherNode.equals(nextMatch)) {
              found = false;
            }
          }
          if (found) {
            // nodeAttrMatch already checks negDesc, so no need to
            // check for that here
            finished = false;
            break;
          }
        }
      } // end while

      if ( ! finished) { // I successfully matched.
        matchedOnce = false;
        if (myNode.name != null) {
          // note: have to fill in the map as we go for backreferencing
          if (!namesToNodes.containsKey(myNode.name)) {
            // log.info("making namedFirst");
            namedFirst = true;
          }
          // log.info("adding named node: " + myNode.name + "=" +
          // nextMatch.word());
          namesToNodes.put(myNode.name, nextMatch);
        }
        if (myNode.reln.getName() != null) {
          if (!namesToRelations.containsKey(myNode.reln.getName()))
            relnNamedFirst = true;
          namesToRelations.put(myNode.reln.getName(), nextMatchReln);
        }
        if (myNode.reln.getEdgeName() != null) {
          if (!namesToEdges.containsKey(myNode.reln.getEdgeName()))
            edgeNamedFirst = true;
          namesToEdges.put(myNode.reln.getEdgeName(), new MatchedEdge(nextMatchEdge, currentGraph));
        }
        commitVariableGroups(tempVariableStrings); // commit my variable groups.
      }
      // finished is false exiting this if and only if nextChild exists
      // and has a label or backreference that matches
      // (also it will just have been reset)
    }

    private void commitVariableGroups(VariableStrings tempVariableStrings) {
      committedVariables = true; // commit all my variable groups.
      localVariableStrings = tempVariableStrings;
      variableStrings.setVars(tempVariableStrings);
    }

    private void decommitVariableGroups() {
      if (committedVariables) {
        variableStrings.unsetVars(localVariableStrings);
        localVariableStrings = null;
      }
      committedVariables = false;
    }

    private void decommitNamedNodes() {
      if (namesToNodes.containsKey(myNode.name) && namedFirst) {
        namedFirst = false;
        namesToNodes.remove(myNode.name);
      }
    }

    private void decommitNamedRelations() {
      if (namesToRelations.containsKey(myNode.reln.name) && relnNamedFirst) {
        relnNamedFirst = false;
        namesToRelations.remove(myNode.reln.name);
      }
      if (namesToEdges.containsKey(myNode.reln.edgeName) && edgeNamedFirst) {
        edgeNamedFirst = false;
        namesToEdges.remove(myNode.reln.edgeName);
      }
    }

    /**
     * Whether the current candidate node counts as a match.
     *<br>
     * A NodePattern binds one node, so a candidate matches once.  The
     * relations which used to be checked here now belong to the
     * HeadedPattern which wraps this one.
     */
    private boolean matchChild() {
      // entering here (given that it's called only once in matches())
      // we know finished is false, and either nextChild == null
      // (meaning goToNextChild has not been called) or nextChild exists
      // and has a label or backreference that matches
      if (nextMatch == null) { // I haven't been initialized yet, so my child
                               // certainly can't be matched yet.
        return false;
      }
      if (!matchedOnce) {
        matchedOnce = true;
        return true;
      }
      return false;
    }

    // find the next local match
    @Override
    public boolean matches() {
      // System.out.println(toString());
      // System.out.println(namesToNodes);
      // log.info("matches: " + myNode.reln);
      // this is necessary so that a negated node matches only once
      if (finished) {
        // System.out.println(false);
        return false;
      }
      while (!finished) {
        if (matchChild()) {
          if (myNode.isNegated()) {
            // negated node only has to fail once
            finished = true;
            return false; // cannot be optional and negated
          } else {
            // an optional relation does not stop here: every edge which
            // satisfies it is a match, the same as a required relation
            matchedAny = true;
            // System.out.println(true);
            return true;
          }
        } else {
          goToNextNodeMatch();
        }
      }
      if (myNode.isNegated()) { // couldn't match my relation/pattern, so succeeded!
        return true;
      } else { // couldn't match my relation/pattern, so failed!
        nextMatch = null;
        decommitVariableGroups();
        decommitNamedNodes();
        decommitNamedRelations();
        // an optional relation which matched nothing at all still lets
        // the node through, with its names left unbound.  if it matched
        // something, those matches have already been returned and there
        // is no unbound case to add
        return myNode.isOptional() && !matchedAny;
      }
    }

    @Override
    public IndexedWord getMatch() {
      return nextMatch;
    }

    @Override
    SemgrexPattern getPattern() {
      return myNode;
    }

    @Override
    public SemgrexGraphName getGraph() {
      return currentGraph;
    }

    /**
     * An alignment relation crosses to the other sentence, so the relations
     * written after this node are matched there.
     *<br>
     * This matcher keeps the near side for itself: the alignment is walked
     * in the direction of the side it started from, and ALIGNMENT's own
     * iterator reads the map rather than either graph.
     */
    @Override
    public SemgrexGraphs getGraphs() {
      if (myNode.reln instanceof GraphRelation.ALIGNMENT) {
        return graphs.crossAlignment();
      }
      return graphs;
    }

    @Override
    public String toString() {
      return "node matcher for: " + myNode.localString();
    }

  } // end static class NodeMatcher

}
