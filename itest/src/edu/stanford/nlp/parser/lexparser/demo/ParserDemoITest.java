package edu.stanford.nlp.parser.lexparser.demo;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import edu.stanford.nlp.parser.lexparser.LexicalizedParser;

public class ParserDemoITest {

  private static LexicalizedParser parser; // = null;

  @BeforeEach
  public void setUp() throws Exception {
    synchronized(ParserDemoITest.class) {
      if (parser == null) {
        parser = LexicalizedParser.loadModel();
      }
    }
  }

  @Test
  public void testAPI() {
    ParserDemo.demoAPI(parser);
  }

  @Test
  public void testDP(@TempDir Path tempDir) throws IOException {
    File temp = tempDir.resolve("ParserDemoITest.txt").toFile();
    BufferedWriter out = new BufferedWriter(new FileWriter(temp));
    out.write("This is a small test file.\n");
    out.close();

    ParserDemo.demoDP(parser, temp.getPath());
  }

}
