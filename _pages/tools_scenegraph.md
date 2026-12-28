---
layout: page
title: Scenegraph Parser
keywords: scenegraph
permalink: '/tools_scenegraph.html'
nav_order: 11
toc: true
parent: Additional Tools
---

### About

Scene Graphs are a graph-based semantic representation of image contents. They
encode the objects in an image, their attributes and the relationships between
objects. This system takes a single-sentence image description and parses it
into a scene graph as described in the paper:

> Sebastian Schuster, Ranjay Krishna, Angel Chang, Li Fei-Fei, and Christopher
> D. Manning. 2015. [Generating Semantically Precise Scene Graphs from Textual
> Descriptions for Improved Image
> Retrieval](https://aclanthology.org/W15-2812.pdf). In _Proceedings of the Fourth Workshop on Vision and
> Language (VL15)_. [[bib](https://aclanthology.org/W15-2812.bib)]


The system requires Java 11 or later to be installed (Java 8 before CoreNLP 4.6.0).  The current version of SceneGraph is included in [Stanford CoreNLP](index.html).


The system is **licensed under the [GNU General Public License](https://www.gnu.org/licenses/gpl-2.0.html)** (v2 or later). Source is
included. The package includes components for command-line invocation, and a
Java API.

### Download

To run the code, you need the CoreNLP jar and the CoreNLP models jar in your
classpath. Both are included in the [CoreNLP download](download.md).

### Older versions

These older versions are separate jars, which need to be in your classpath along with the CoreNLP jars.

This version is updated to work with [CoreNLP 4.2.0](https://downloads.cs.stanford.edu/nlp/software/stanford-corenlp-4.2.0.zip):
[Download the Scene Graph Parser](https://nlp.stanford.edu/projects/scenegraph/scenegraph-2.0.jar)
[0.2 MB]  



This is the original version, which works with [CoreNLP 3.6.0](https://downloads.cs.stanford.edu/nlp/software/stanford-corenlp-full-2015-12-09.zip) [404 MB]  
[Download the Scene Graph Parser](https://nlp.stanford.edu/projects/scenegraph/scenegraph-1.0.jar)
[0.2 MB]  
The source code for the Scene Graph Parser is included in the jar file.  
  

### Usage

You can either run the parser programmatically or in interactive mode through
the command line.

To parse sentences interactively, run the following command from the directory
of the CoreNLP distribution.

```bash
java -mx2g -cp "*" edu.stanford.nlp.scenegraph.RuleBasedParser
```

Alternatively, you can also run the parser programmatically as follows.

```java
import edu.stanford.nlp.scenegraph.RuleBasedParser;
import edu.stanford.nlp.scenegraph.SceneGraph;

String sentence = "A brown fox chases a white rabbit.";

RuleBasedParser parser = new RuleBasedParser();
SceneGraph sg = parser.parse(sentence);

// printing the scene graph in a readable format
System.out.println(sg.toReadableString());

// printing the scene graph in JSON form
// the arguments are the id, URL, and description of the image
System.out.println(sg.toJSON(0, "", sentence));
```

The [CoreNLP server](corenlp-server.md) can also do this, with its `/scenegraph` endpoint.

### Questions

Please post any questions, feedback, or bug reports [on our GitHub](https://github.com/stanfordnlp/CoreNLP).
There are also [mailing lists](contact.md#mailing-lists).
