package edu.stanford.nlp.pipeline;

import java.util.ArrayList;
import java.util.List;

import org.junit.Assert;
import org.junit.Test;

import edu.stanford.nlp.ling.CoreAnnotations;
import edu.stanford.nlp.ling.CoreLabel;
import edu.stanford.nlp.ling.IndexedWord;
import edu.stanford.nlp.semgraph.SemanticGraph;
import edu.stanford.nlp.trees.ud.CoNLLUFeatures;

/**
 * A test of a few specific methods in the ProtobufAnnotationSerializer
 *
 * @author John Bauer
 */
public class ProtobufAnnotationSerializerTest {
  /** Test serializing a graph and deserializing it */
  @Test
  public void testDependencySerialization() {
    checkGraphReversible("[A/foo-3 obj> B/bar-1 obj> C-4 nsubj> [D-2 obj> E-0]]", false);
  }

  /** Test that it still works if one of the nodes has an emptyIndex */
  @Test
  public void testDependencySerializationWithEmpty() {
    checkGraphReversible("[A/foo-3 obj> B/bar-1 obj> C-4 nsubj> [D-1.1 obj> E-0]]", false);
  }

  /**
   * Test that the legacy version of passing around root information still works.
   * After all, there may be old versions of software or old serialized graphs out there.
   */
  @Test
  public void testDependencySerializationLegacyRoots() {
    checkGraphReversible("[A/foo-3 obj> B/bar-1 obj> C-4 nsubj> [D-2 obj> E-0]]", true);
  }

  /** The MWT annotations, including features on the MWT itself, survive a trip through the proto */
  @Test
  public void testMWTSerialization() {
    ProtobufAnnotationSerializer serializer = new ProtobufAnnotationSerializer();

    CoreLabel word = new CoreLabel();
    word.setWord("a");
    word.setIsMWT(true);
    word.setIsMWTFirst(true);
    word.set(CoreAnnotations.MWTTokenTextAnnotation.class, "al");
    word.set(CoreAnnotations.MWTTokenMiscAnnotation.class, "Foo=Bar");
    word.set(CoreAnnotations.MWTTokenFeatsAnnotation.class, new CoNLLUFeatures("Typo=Yes"));
    word.set(CoreAnnotations.CoNLLUFeats.class, new CoNLLUFeatures("Gender=Masc"));

    CoreNLPProtos.Token proto = serializer.toProto(word);
    Assert.assertEquals(1, proto.getMwtFeatures().getKeyCount());
    CoreLabel unpacked = serializer.fromProto(proto);

    Assert.assertEquals(new CoNLLUFeatures("Typo=Yes"), unpacked.get(CoreAnnotations.MWTTokenFeatsAnnotation.class));
    Assert.assertEquals(new CoNLLUFeatures("Gender=Masc"), unpacked.get(CoreAnnotations.CoNLLUFeats.class));
    Assert.assertEquals("Foo=Bar", unpacked.get(CoreAnnotations.MWTTokenMiscAnnotation.class));
    Assert.assertEquals("al", unpacked.get(CoreAnnotations.MWTTokenTextAnnotation.class));

    // a word with no MWT features doesn't get an empty set of them
    CoreLabel plain = new CoreLabel();
    plain.setWord("parque");
    proto = serializer.toProto(plain);
    Assert.assertFalse(proto.hasMwtFeatures());
    Assert.assertNull(serializer.fromProto(proto).get(CoreAnnotations.MWTTokenFeatsAnnotation.class));
  }

  private void checkGraphReversible(String rawGraph, boolean legacyRoots) {
    ProtobufAnnotationSerializer serializer = new ProtobufAnnotationSerializer();

    // test some with tags and some without
    SemanticGraph sg = SemanticGraph.valueOf(rawGraph);

    CoreNLPProtos.DependencyGraph graphProto = serializer.toProto(sg, true);
    List<CoreLabel> labels = new ArrayList<>();
    for (CoreNLPProtos.Token tokenProto : graphProto.getTokenList()) {
      CoreLabel nextToken = serializer.fromProto(tokenProto);
      labels.add(nextToken);
    }

    if (legacyRoots) {
      CoreNLPProtos.DependencyGraph.Builder builder = CoreNLPProtos.DependencyGraph.newBuilder();
      builder.mergeFrom(graphProto);
      builder.clearRootNode();
      graphProto = builder.build();
    }

    SemanticGraph unpacked = serializer.fromProto(graphProto, labels, null);
    Assert.assertEquals(sg, unpacked);
  }

}
