package edu.stanford.nlp.pipeline.webapp;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.xml.transform.Templates;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;

import nu.xom.Document;

import org.apache.commons.lang3.StringEscapeUtils;

import edu.stanford.nlp.io.RuntimeIOException;
import edu.stanford.nlp.pipeline.Annotation;
import edu.stanford.nlp.pipeline.StanfordCoreNLP;
import edu.stanford.nlp.pipeline.XMLOutputter;

/** @author Gabor Angeli */
public class CoreNLPServlet extends HttpServlet {

  private static final long serialVersionUID = 1L;

  private StanfordCoreNLP pipeline;

  /** The compiled stylesheet for the pretty print format.  This can be shared between threads. */
  private Templates corenlpStylesheet;

  private String defaultFormat = "pretty";

  private static final int MAXIMUM_QUERY_LENGTH = 4096;

  private static final String[] VISUALISE_SCRIPTS = {
    "jquery-3.8.0.min.js", "chosen-1.8.7.jquery.min.js", "head.load.min.js", "corenlp-brat.js"
  };

  @Override
  public void init() throws ServletException {
    pipeline = new StanfordCoreNLP();

    try (InputStream stylesheet = getServletContext().
                                    getResourceAsStream("/WEB-INF/data/CoreNLP-to-HTML.xsl")) {
      corenlpStylesheet = TransformerFactory.newInstance().newTemplates(new StreamSource(stylesheet));
    } catch (IOException | TransformerException e) {
      throw new ServletException(e);
    }
  }

  @Override
  public void doGet(HttpServletRequest request, HttpServletResponse response)
    throws ServletException, IOException {
    if (request.getCharacterEncoding() == null) {
      request.setCharacterEncoding("utf-8");
    }
    response.setContentType("text/html; charset=UTF-8");

    this.getServletContext().getRequestDispatcher("/header.jsp").
      include(request, response);
    addResults(request, response);
    this.getServletContext().getRequestDispatcher("/footer.jsp").
      include(request, response);
  }

  @Override
  public void doPost(HttpServletRequest request, HttpServletResponse response)
    throws ServletException, IOException {
    doGet(request, response);
  }

  public void addResults(HttpServletRequest request,
                         HttpServletResponse response)
    throws ServletException, IOException {
    String input = request.getParameter("input");
    if (input == null) {
      return;
    }
    input = input.trim();
    if (input.isEmpty()) {
      return;
    }

    PrintWriter out = response.getWriter();
    if (input.length() > MAXIMUM_QUERY_LENGTH) {
      out.print("<div>This query is too long.  If you want to run very long queries, please download and use our <a href=\"http://nlp.stanford.edu/software/corenlp.html\">publicly released distribution</a>.</div>");
      return;
    }

    Annotation annotation = new Annotation(input);
    pipeline.annotate(annotation);

    String outputFormat = request.getParameter("outputFormat");
    if (outputFormat == null || outputFormat.trim().isEmpty()) {
      outputFormat = this.defaultFormat;
    }

    switch (outputFormat) {
      case "xml":
        outputXml(out, annotation);
        break;
      case "json":
        outputJson(out, annotation);
        break;
      case "conll":
        outputCoNLL(out, annotation);
        break;
      case "pretty":
        outputPretty(out, annotation);
        break;
      default:
        outputVisualise(out, annotation);
        break;
    }
  }

  /**
   * Writes the divs for the visualizations, along with the annotation as JSON.
   * The drawing is done in the browser by the same scripts that the CoreNLP server uses,
   * which are in edu/stanford/nlp/pipeline/demo
   */
  public void outputVisualise(PrintWriter out, Annotation annotation)
    throws ServletException, IOException {
    // Note: A lot of the HTML generation in this method could/should be
    // done at a templating level, but as-of-yet I am not entirely sure how
    // this should be done in jsp. Also, a lot of the HTML is unnecessary
    // for the other outputs such as pretty print and XML.

    // Insert divs that will be used for each visualisation type.
    // The ids are the ones which render() in corenlp-brat.js looks for.
    final int visualiserDivPxWidth = 700;
    Map<String, String> nameById = new LinkedHashMap<>();
    nameById.put("pos", "Part-of-Speech");
    nameById.put("ner", "Named Entity Recognition");
    nameById.put("coref", "Coreference");
    nameById.put("deps", "Basic Dependencies");
    nameById.put("deps2", "Enhanced++ Dependencies");
    for (Map.Entry<String, String> entry : nameById.entrySet()) {
      out.println("<h2>" + entry.getValue() + ":</h2>");
      out.println("<div id=\"" + entry.getKey() + "\" style=\"width:"
          + visualiserDivPxWidth + "px\"></div>");
      out.println();
    }

    // Inject the brat stylesheet (removing this line breaks visualisation).
    out.println("<link rel=\"stylesheet\" type=\"text/css\" href=\"style-vis.css\"/>");

    // corenlp-brat.js needs the other scripts to be loaded first.
    // It loads the rest of brat itself.
    for (String script : VISUALISE_SCRIPTS) {
      out.println("<script type=\"text/javascript\" src=\"" + script + "\"></script>");
    }

    StringWriter json = new StringWriter();
    pipeline.jsonPrint(annotation, json);
    out.println("<script type=\"text/javascript\">");
    out.println("render(" + escapeJsonForScript(json.toString()) + ");");
    out.println("</script>");

    // Link to brat, I hope this is okay to have here...
    out.println("<p>Visualisation provided using the " +
        "<a href=\"http://brat.nlplab.org/\">brat " +
        "visualisation/annotation software</a>.</p>");
  }

  /**
   * Escapes JSON so that it can be used in a script element.
   * With no {@code <} characters, text such as {@code </script>} cannot end the script.
   */
  static String escapeJsonForScript(String json) {
    return json.replace("<", "\\u003c");
  }

  public void outputPretty(PrintWriter out, Annotation annotation)
    throws ServletException {
    try {
      Document input = XMLOutputter.annotationToDoc(annotation, pipeline);
      corenlpStylesheet.newTransformer().transform(new StreamSource(new StringReader(input.toXML())),
                                                   new StreamResult(out));
    } catch (TransformerException e) {
      throw new ServletException(e);
    }
  }

  private static void outputByWriter(Consumer<StringWriter> printer, PrintWriter out) {
    StringWriter output = new StringWriter();
    printer.accept(output);
    output.flush();

    String escapedXml = StringEscapeUtils.escapeHtml4(output.toString());
    String[] lines = escapedXml.split("\n");
    out.print("<div><pre>");
    for (String line : lines) {
      int numSpaces = 0;
      while (numSpaces < line.length() && line.charAt(numSpaces) == ' ') {
        out.print("&nbsp;");
        ++numSpaces;
      }
      out.print(line.substring(numSpaces));
      out.print("\n");
    }
    out.print("</pre></div>");
  }

  public void outputXml(PrintWriter out, Annotation annotation) throws IOException {
    outputByWriter(writer -> {
      try {
        pipeline.xmlPrint(annotation, writer);
      } catch (IOException e) {
        throw new RuntimeIOException(e);
      }
    }, out);
  }

  public void outputJson(PrintWriter out, Annotation annotation) throws IOException {
    outputByWriter(writer -> {
      try {
        pipeline.jsonPrint(annotation, writer);
      } catch (IOException e) {
        throw new RuntimeIOException(e);
      }
    }, out);
  }

  public void outputCoNLL(PrintWriter out, Annotation annotation) throws IOException {
    outputByWriter(writer -> {
      try {
        pipeline.conllPrint(annotation, writer);
      } catch (IOException e) {
        throw new RuntimeIOException(e);
      }
    }, out);
  }

}
