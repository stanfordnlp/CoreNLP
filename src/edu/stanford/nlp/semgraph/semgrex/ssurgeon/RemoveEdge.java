package edu.stanford.nlp.semgraph.semgrex.ssurgeon;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import edu.stanford.nlp.ling.IndexedWord;
import edu.stanford.nlp.semgraph.semgrex.SemgrexGraphName;
import edu.stanford.nlp.semgraph.semgrex.SemgrexGraphs;
import edu.stanford.nlp.semgraph.semgrex.SemgrexMatch;
import edu.stanford.nlp.trees.GrammaticalRelation;
import edu.stanford.nlp.semgraph.SemanticGraph;
import edu.stanford.nlp.semgraph.SemanticGraphEdge;

/**
 * Removes the edge with the given relation type (string name), between
 * two named nodes in a graph match.
 * @author yeh1
 *
 */
public class RemoveEdge extends SsurgeonEdit {
  /** The name of this edit in an Ssurgeon script */
  public static final String LABEL = "removeEdge";

  /** The relation to remove, or null to remove edges of any relation */
  protected GrammaticalRelation relation; // Name of the matched relation type
  /** Name of the governor in the match, or {@link #WILDCARD_NODE} */
  protected String govName; // Name of governor of this reln, in match
  /** Name of the dependent in the match, or {@link #WILDCARD_NODE} */
  protected String depName; // Name of the dependent in this reln, in match
  /** The graph this edit works on */
  protected final SemgrexGraphName graph;

  /**
   * Creates an edit which removes the edges between two named nodes.
   *
   * @param relation The relation to remove, or null to remove edges of any relation
   * @param govName Name of the governor, or null or {@link #WILDCARD_NODE} for any governor
   * @param depName Name of the dependent, or null or {@link #WILDCARD_NODE} for any dependent
   * @throws SsurgeonParseException if neither a governor nor a dependent is named
   */
  public RemoveEdge(GrammaticalRelation relation, String govName, String depName) {
    this(relation, govName, depName, SemgrexGraphName.BASIC);
  }

  /**
   * Creates an edit which removes the edges between two named nodes in the given graph.
   *
   * @param relation The relation to remove, or null to remove edges of any relation
   * @param govName Name of the governor, or null or {@link #WILDCARD_NODE} for any governor
   * @param depName Name of the dependent, or null or {@link #WILDCARD_NODE} for any dependent
   * @param graph The graph to remove the edges from
   * @throws SsurgeonParseException if neither a governor nor a dependent is named
   */
  public RemoveEdge(GrammaticalRelation relation, String govName, String depName, SemgrexGraphName graph) {
    this.relation = relation;
    this.govName = govName == null ? WILDCARD_NODE : govName;
    this.depName = depName == null ? WILDCARD_NODE : depName;
    if (this.govName.equals(WILDCARD_NODE) && this.depName.equals(WILDCARD_NODE)) {
      throw new SsurgeonParseException("removeEdge needs a -gov or a -dep, or both");
    }
    this.graph = graph;
  }

  @Override
  public String toEditString() {
    StringWriter buf = new StringWriter();
    buf.write(LABEL); buf.write("\t");
    if (relation != null) {
      buf.write(Ssurgeon.RELN_ARG);buf.write(" ");
      buf.write(relation.toString()); buf.write("\t");
    }
    // a governor or dependent which may be any node is left out, as it is
    // written in an edit
    List<String> nodes = new ArrayList<>();
    if (!govName.equals(WILDCARD_NODE)) {
      nodes.add(Ssurgeon.GOV_NODENAME_ARG + " " + govName);
    }
    if (!depName.equals(WILDCARD_NODE)) {
      nodes.add(Ssurgeon.DEP_NODENAME_ARG + " " + depName);
    }
    buf.write(String.join("\t", nodes));
    if (graph != SemgrexGraphName.BASIC) {
      buf.write("\t");
      buf.write(Ssurgeon.GRAPH_ARG); buf.write(" ");
      buf.write(graph.lowerName);
    }
    return buf.toString();
  }

  /** Used in place of the gov or dep name to match any node */
  public static final String WILDCARD_NODE = "**WILDNODE**";

  /**
   * Remove all edges from gov to dep that match the relation name.
   *<br>
   * Either gov or dep can be left out, or be **WILDNODE**, representing
   * that all edges to or from the other node of that type should be removed.
   *<br>
   * You cannot leave out both gov and dep, though.
   *<br>
   * This will not update anything the second time executed on the
   * same graph.
   *<br>
   * The edges are removed from this edit's graph.  A named node which
   * that graph does not have has no edges in it to remove.
   */
  @Override
  public boolean evaluate(SemgrexGraphs graphs, SemgrexMatch sm) {
    SemanticGraph sg = graphs.get(graph);
    if (sg == null) {
      return false;
    }
    boolean govWild = govName.equals(WILDCARD_NODE);
    boolean depWild = depName.equals(WILDCARD_NODE);
    IndexedWord govNode = sm.getNode(govName);
    IndexedWord depNode = sm.getNode(depName);
    if ((govNode != null && !sg.containsVertex(govNode)) || (depNode != null && !sg.containsVertex(depNode))) {
      return false;
    }
    boolean success = false;

    List<SemanticGraphEdge> edgesToDelete = null;
    if (govNode != null && depNode != null) {
      if (relation == null) {
        edgesToDelete = new ArrayList<>(sg.getAllEdges(govNode, depNode));
      } else {
        SemanticGraphEdge edge = sg.getEdge(govNode, depNode, relation);
        while (edge != null) {
          if (!sg.removeEdge(edge)) {
            throw new IllegalStateException("Found an edge and tried to delete it, but somehow this didn't work!  " + edge);
          }
          edge = sg.getEdge(govNode, depNode, relation);
          success = true;
        }
      }
    } else if (depNode != null && govWild) {
      // dep known, wildcard gov
      if (relation == null) {
        edgesToDelete = new ArrayList<>();
        sg.incomingEdgeIterable(depNode).forEach(edgesToDelete::add);
      } else {
        edgesToDelete = new ArrayList<>();
        for (SemanticGraphEdge edge : sg.incomingEdgeIterable(depNode)) {
          if (edge.getRelation().equals(relation)) {
            edgesToDelete.add(edge);
          }
        }
      }
    } else if (govNode != null && depWild) {
      // gov known, wildcard dep
      if (relation == null) {
        edgesToDelete = new ArrayList<>();
        sg.outgoingEdgeIterable(govNode).forEach(edgesToDelete::add);
      } else {
        edgesToDelete = new ArrayList<>();
        for (SemanticGraphEdge edge : sg.outgoingEdgeIterable(govNode)) {
          if (edge.getRelation().equals(relation)) {
            edgesToDelete.add(edge);
          }
        }
      }
    }

    if (edgesToDelete != null) {
      for (SemanticGraphEdge edge : edgesToDelete) {
        if (!sg.removeEdge(edge)) {
          throw new IllegalStateException("Found an edge and tried to delete it, but somehow this didn't work!  " + edge);
        }
        success = true;
      }
    }

    // will be true if at least one edge was removed
    return success;
  }

  /**
   * The graph this edit works on, if it is not the basic graph.
   */
  @Override
  public Set<SemgrexGraphName> requiredGraphs() {
    return graph == SemgrexGraphName.BASIC ? Collections.emptySet() : Collections.singleton(graph);
  }


    /**
     * Returns the name of the dependent node.
     *
     * @return The dependent name, or {@link #WILDCARD_NODE} for any dependent
     */
    public String getDepName() {
      return depName;
    }


    /**
     * Returns the name of the governor node.
     *
     * @return The governor name, or {@link #WILDCARD_NODE} for any governor
     */
    public String getGovName() {
      return govName;
    }

    /**
     * Returns the name of the relation to remove.
     *
     * @return The relation name, or null if edges of any relation are removed
     */
    public String getRelationName() {
      return relation == null ? null : relation.toString();
    }
  }
